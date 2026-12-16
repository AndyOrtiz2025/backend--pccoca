package gt.pccoca.backend.auth.service;

import gt.pccoca.backend.auth.entity.RestablecerContrasena;
import gt.pccoca.backend.auth.repository.RestablecerContrasenaRepository;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.mail.Correo;
import gt.pccoca.backend.shared.mail.EnviadorCorreo;
import gt.pccoca.backend.shared.security.LimiteIntentos;
import gt.pccoca.backend.usuarios.entity.Usuario;
import gt.pccoca.backend.usuarios.repository.UsuarioRepository;
import gt.pccoca.backend.usuarios.service.ReglasUsuario;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Olvidé mi contraseña" (solo Paola y Oscar, por correo).
 *
 * <ul>
 * <li>La respuesta es siempre la misma, exista o no el correo.</li>
 * <li>El enlace vence en 30 minutos, sirve una sola vez y pedir otro anula los anteriores.</li>
 * <li>Solo se guarda el hash del token.</li>
 * <li>Cada 15 minutos: 3 pedidos por correo y 10 por red.</li>
 * </ul>
 */
@Service
public class RestablecerService {

	public static final Duration VIGENCIA_ENLACE = Duration.ofMinutes(30);
	public static final int MAX_POR_CORREO = 3;
	public static final int MAX_POR_RED = 10;

	public static final String MSG_ENVIADO = "Si el correo es válido, te enviamos un mensaje para continuar.";
	public static final String CODIGO_DEMASIADOS = "DEMASIADOS_INTENTOS";
	public static final String MSG_DEMASIADOS = "Ya pediste varios enlaces. Espera 15 minutos e intenta de nuevo.";
	public static final String CODIGO_ENLACE = "ENLACE_INVALIDO";
	public static final String MSG_ENLACE = "El enlace ya no es válido. Pide uno nuevo.";

	private final UsuarioRepository usuarios;
	private final RestablecerContrasenaRepository enlaces;
	private final SesionService sesiones;
	private final PasswordEncoder encoder;
	private final EnviadorCorreo correos;
	private final LimiteIntentos limite;
	private final Clock clock;
	private final String origenApp;
	private final SecureRandom aleatorio = new SecureRandom();

	public RestablecerService(UsuarioRepository usuarios, RestablecerContrasenaRepository enlaces,
			SesionService sesiones, PasswordEncoder encoder, EnviadorCorreo correos, LimiteIntentos limite,
			Clock clock, @Value("${pccoca.app-origin}") String origenApp) {
		this.usuarios = usuarios;
		this.enlaces = enlaces;
		this.sesiones = sesiones;
		this.encoder = encoder;
		this.correos = correos;
		this.limite = limite;
		this.clock = clock;
		this.origenApp = origenApp.replaceAll("/+$", "");
	}

	@Transactional
	public void solicitar(String correo, String ip) {
		String limpio = correo.strip().toLowerCase(Locale.ROOT);
		String claveRed = "olvido-ip:" + ip;
		String claveCorreo = "olvido-correo:" + limpio;
		if (limite.bloqueado(claveRed, MAX_POR_RED) || limite.bloqueado(claveCorreo, MAX_POR_CORREO)) {
			throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, CODIGO_DEMASIADOS, MSG_DEMASIADOS);
		}
		limite.registrar(claveRed);
		limite.registrar(claveCorreo);

		usuarios.findByCorreoIgnoreCase(limpio)
				.filter(u -> u.estaActivo() && u.getRol().esAdmin())
				.ifPresent(this::mandarEnlace);
	}

	@Transactional
	public void restablecer(String token, String nueva, String confirmar) {
		ReglasUsuario.validarNueva(nueva, confirmar);
		Instant ahora = Instant.now(clock);
		RestablecerContrasena enlace = enlaces.findByTokenHash(hash(token))
				.filter(e -> e.sirve(ahora))
				.orElseThrow(RestablecerService::enlaceInvalido);
		Usuario usuario = usuarios.findById(enlace.getUsuarioId())
				.filter(u -> u.estaActivo() && u.getRol().esAdmin())
				.orElseThrow(RestablecerService::enlaceInvalido);
		enlace.marcarUsado(ahora);
		usuario.setContrasenaHash(encoder.encode(nueva));
		usuario.setIntentosFallidos(0);
		usuario.setBloqueadoHasta(null);
		sesiones.cerrarTodas(usuario.getId());
	}

	private void mandarEnlace(Usuario usuario) {
		Instant ahora = Instant.now(clock);
		enlaces.anularAnteriores(usuario.getId(), ahora);
		byte[] bytes = new byte[32];
		aleatorio.nextBytes(bytes);
		String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		enlaces.save(new RestablecerContrasena(usuario.getId(), hash(token), ahora.plus(VIGENCIA_ENLACE)));

		String enlace = origenApp + "/restablecer?token=" + token;
		correos.enviar(new Correo(usuario.getCorreo(), "PC Coca: crea tu nueva contraseña", """
				Hola, %s:

				Pediste crear una nueva contraseña para entrar al sistema de PC Coca.
				Abre este enlace para hacerlo (vence en 30 minutos y sirve una sola vez):

				%s

				Si no lo pediste, ignora este correo: tu contraseña sigue igual.
				""".formatted(usuario.getNombre(), enlace)));
	}

	static String hash(String token) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		} catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256 no disponible", ex);
		}
	}

	private static BusinessException enlaceInvalido() {
		return BusinessException.conflict(CODIGO_ENLACE, MSG_ENLACE);
	}
}
