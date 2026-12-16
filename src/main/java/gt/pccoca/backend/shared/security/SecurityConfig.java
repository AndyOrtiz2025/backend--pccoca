package gt.pccoca.backend.shared.security;

import gt.pccoca.backend.auth.service.SesionService;
import gt.pccoca.backend.shared.exception.CodigosError;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Seguridad cerrada por defecto: todo pide sesión (401) salvo entrar, recuperar la contraseña,
 * la salud del servicio y, solo en desarrollo, la documentación.
 *
 * <ul>
 * <li>El BFF de Next.js manda el JWT como Bearer. Se revisa la firma y, además, que la sesión
 * siga abierta en la tabla de sesiones ({@link SesionService#validar}).</li>
 * <li>Sin sesión de servidor ni cookies.</li>
 * <li>CSRF: el backend no usa cookies, así que un ataque CSRF no tiene con qué. Aun así, por si
 * algún día un navegador llegara directo: toda escritura que traiga cookies se rechaza (403),
 * porque el BFF de Next.js nunca reenvía cookies al backend.</li>
 * <li>Sin CORS: el navegador nunca llama a este backend directamente.</li>
 * <li>Los permisos por rol van en cada operación con {@code @PreAuthorize}.</li>
 * </ul>
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

	private static final String[] RUTAS_PUBLICAS = { "/actuator/health", "/actuator/health/**", "/error" };
	private static final String[] RUTAS_SIN_SESION = { "/api/v1/auth/login", "/api/v1/auth/password/forgot",
			"/api/v1/auth/password/reset" };
	private static final String[] RUTAS_DOCUMENTACION = { "/api-docs", "/api-docs/**", "/swagger-ui.html",
			"/swagger-ui/**" };
	private static final Set<String> METODOS_DE_LECTURA = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	SecurityFilterChain api(HttpSecurity http, ApiErrorWriter errores, SesionService sesiones,
			@Value("${springdoc.api-docs.enabled:false}") boolean documentacion) throws Exception {
		AuthenticationEntryPoint sinSesion = (req, res, ex) -> errores.escribir(req, res, HttpStatus.UNAUTHORIZED,
				CodigosError.UNAUTHORIZED, CodigosError.MSG_SIN_SESION);
		Converter<Jwt, AbstractAuthenticationToken> sesionVigente = token -> sesiones.validar(token)
				.<AbstractAuthenticationToken>map(SesionAuthentication::new)
				.orElseThrow(() -> new InvalidBearerTokenException("La sesión ya no es válida"));

		http.csrf(csrf -> csrf.requireCsrfProtectionMatcher(SecurityConfig::escrituraConCookies))
				.cors(AbstractHttpConfigurer::disable)
				.httpBasic(AbstractHttpConfigurer::disable)
				.formLogin(AbstractHttpConfigurer::disable)
				.logout(AbstractHttpConfigurer::disable)
				.requestCache(AbstractHttpConfigurer::disable)
				.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(rutas -> {
					rutas.requestMatchers(RUTAS_PUBLICAS).permitAll();
					rutas.requestMatchers(HttpMethod.POST, RUTAS_SIN_SESION).permitAll();
					if (documentacion) {
						rutas.requestMatchers(RUTAS_DOCUMENTACION).permitAll();
					}
					rutas.anyRequest().authenticated();
				})
				.oauth2ResourceServer(o -> o
						.authenticationEntryPoint(sinSesion)
						.jwt(j -> j.jwtAuthenticationConverter(sesionVigente)))
				.addFilterAfter(new ActividadSesionFilter(sesiones), BearerTokenAuthenticationFilter.class)
				.exceptionHandling(e -> e
						.authenticationEntryPoint(sinSesion)
						.accessDeniedHandler((req, res, ex) -> errores.escribir(req, res, HttpStatus.FORBIDDEN,
								CodigosError.ACCESS_DENIED, CodigosError.MSG_SIN_PERMISO)));
		return http.build();
	}

	/** Pide token CSRF (que nunca tendrá) a las escrituras con cookies: solo un navegador las manda. */
	static boolean escrituraConCookies(HttpServletRequest req) {
		return !METODOS_DE_LECTURA.contains(req.getMethod()) && req.getHeader(HttpHeaders.COOKIE) != null;
	}
}
