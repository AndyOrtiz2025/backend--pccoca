package gt.pccoca.backend.shared.security;

import gt.pccoca.backend.shared.exception.CodigosError;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Seguridad cerrada por defecto: todo pide sesión (401) salvo la salud del servicio y, solo en
 * desarrollo, la documentación de la API.
 *
 * <ul>
 * <li>Sin sesión de servidor ni cookies: el BFF de Next.js manda el JWT como Bearer (PR 2).</li>
 * <li>CSRF: el backend no usa cookies, así que un ataque CSRF no tiene con qué. Aun así, por si
 * algún día un navegador llegara directo: toda escritura que traiga cookies se rechaza (403),
 * porque el BFF de Next.js nunca reenvía cookies al backend.</li>
 * <li>Sin CORS: el navegador nunca llama a este backend directamente.</li>
 * </ul>
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

	private static final String[] RUTAS_PUBLICAS = { "/actuator/health", "/actuator/health/**", "/error" };
	private static final String[] RUTAS_DOCUMENTACION = { "/api-docs", "/api-docs/**", "/swagger-ui.html",
			"/swagger-ui/**" };

	private static final Set<String> METODOS_DE_LECTURA = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

	@Bean
	SecurityFilterChain api(HttpSecurity http, ApiErrorWriter errores,
			@Value("${springdoc.api-docs.enabled:false}") boolean documentacion) throws Exception {
		http.csrf(csrf -> csrf.requireCsrfProtectionMatcher(SecurityConfig::escrituraConCookies))
				.cors(AbstractHttpConfigurer::disable)
				.httpBasic(AbstractHttpConfigurer::disable)
				.formLogin(AbstractHttpConfigurer::disable)
				.logout(AbstractHttpConfigurer::disable)
				.requestCache(AbstractHttpConfigurer::disable)
				.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(rutas -> {
					rutas.requestMatchers(RUTAS_PUBLICAS).permitAll();
					if (documentacion) {
						rutas.requestMatchers(RUTAS_DOCUMENTACION).permitAll();
					}
					rutas.anyRequest().authenticated();
				})
				.exceptionHandling(e -> e
						.authenticationEntryPoint((req, res, ex) -> errores.escribir(req, res,
								HttpStatus.UNAUTHORIZED, CodigosError.UNAUTHORIZED, CodigosError.MSG_SIN_SESION))
						.accessDeniedHandler((req, res, ex) -> errores.escribir(req, res, HttpStatus.FORBIDDEN,
								CodigosError.ACCESS_DENIED, CodigosError.MSG_SIN_PERMISO)));
		return http.build();
	}

	/** Pide token CSRF (que nunca tendrá) a las escrituras con cookies: solo un navegador las manda. */
	static boolean escrituraConCookies(HttpServletRequest req) {
		return !METODOS_DE_LECTURA.contains(req.getMethod()) && req.getHeader(HttpHeaders.COOKIE) != null;
	}
}
