package gt.pccoca.backend.auth.service;

import gt.pccoca.backend.auth.dto.SesionResponse;
import gt.pccoca.backend.auth.entity.Sesion;
import gt.pccoca.backend.auth.repository.SesionRepository;
import gt.pccoca.backend.shared.security.JwtProperties;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.usuarios.entity.Usuario;
import gt.pccoca.backend.usuarios.repository.UsuarioRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sesiones con revocación (modelo de OmniRetail). El token solo dice quién es y qué sesión usa;
 * en cada petición se confirma contra la tabla que la sesión sigue abierta.
 *
 * <ul>
 * <li>Dura 8 horas (un turno) desde el login. El token no se renueva.</li>
 * <li>Se cierra a los 60 minutos sin uso, para todos los roles (la compu del mostrador es compartida).</li>
 * <li>Solo cuenta como uso lo que hace una persona: escrituras y el aviso de actividad. Las
 * lecturas (la campanita, Pendientes que se refresca solo) no renuevan la sesión.</li>
 * </ul>
 */
@Service
public class SesionService {

	public static final Duration DURACION = Duration.ofHours(8);
	public static final Duration INACTIVIDAD_MAXIMA = Duration.ofMinutes(60);
	/** La actividad se escribe como mucho una vez por minuto por sesión. */
	public static final Duration RENOVAR_CADA = Duration.ofMinutes(1);

	public static final String CLAIM_SESION = "sid";
	public static final String CLAIM_ROL = "rol";

	private final SesionRepository sesiones;
	private final UsuarioRepository usuarios;
	private final JwtEncoder encoder;
	private final JwtProperties jwt;
	private final Clock clock;

	public SesionService(SesionRepository sesiones, UsuarioRepository usuarios, JwtEncoder encoder,
			JwtProperties jwt, Clock clock) {
		this.sesiones = sesiones;
		this.usuarios = usuarios;
		this.encoder = encoder;
		this.jwt = jwt;
		this.clock = clock;
	}

	public record SesionNueva(String token, Instant vence) {
	}

	/** Abre una sesión y firma su token. */
	@Transactional
	public SesionNueva abrir(Usuario usuario) {
		Instant ahora = Instant.now(clock);
		Instant vence = ahora.plus(DURACION);
		Sesion sesion = sesiones.save(new Sesion(usuario.getId(), vence, ahora));
		JwtClaimsSet claims = JwtClaimsSet.builder()
				.issuer(jwt.issuer())
				.subject(usuario.getId().toString())
				.issuedAt(ahora)
				.expiresAt(vence)
				.claim(CLAIM_SESION, sesion.getId().toString())
				.claim(CLAIM_ROL, usuario.getRol().valor())
				.build();
		JwsHeader cabecera = JwsHeader.with(MacAlgorithm.HS256).build();
		String token = encoder.encode(JwtEncoderParameters.from(cabecera, claims)).getTokenValue();
		return new SesionNueva(token, vence);
	}

	/**
	 * Confirma que el token corresponde a una sesión abierta. Vacío si no: revocada, vencida, de
	 * otro usuario, con más de 60 minutos sin uso (en ese caso la cierra) o el usuario ya no está activo.
	 */
	@Transactional
	public Optional<UsuarioActual> validar(Jwt token) {
		UUID usuarioId = uuid(token.getSubject());
		UUID sesionId = uuid(token.getClaimAsString(CLAIM_SESION));
		if (usuarioId == null || sesionId == null) {
			return Optional.empty();
		}
		Instant ahora = Instant.now(clock);
		Optional<Sesion> encontrada = sesiones.findById(sesionId);
		if (encontrada.isEmpty()) {
			return Optional.empty();
		}
		Sesion sesion = encontrada.get();
		if (!sesion.getUsuarioId().equals(usuarioId) || sesion.getRevocada() != null
				|| !ahora.isBefore(sesion.getVence())) {
			return Optional.empty();
		}
		if (sesion.getUltimaActividad().plus(INACTIVIDAD_MAXIMA).isBefore(ahora)) {
			sesion.revocar(ahora);
			return Optional.empty();
		}
		Optional<Usuario> usuario = usuarios.findById(usuarioId);
		if (usuario.isEmpty() || !usuario.get().estaActivo()
				|| !usuario.get().getRol().valor().equals(token.getClaimAsString(CLAIM_ROL))) {
			return Optional.empty();
		}
		Usuario u = usuario.get();
		return Optional.of(new UsuarioActual(u.getId(), sesionId, u.getUsuario(), u.getNombre(), u.getRol()));
	}

	/** Lo hizo una persona: renueva la actividad (como mucho una escritura por minuto). */
	@Transactional
	public void registrarActividad(UUID sesionId) {
		Instant ahora = Instant.now(clock);
		sesiones.renovar(sesionId, ahora, ahora.minus(RENOVAR_CADA));
	}

	@Transactional
	public void cerrar(UUID sesionId) {
		sesiones.findById(sesionId).ifPresent(s -> s.revocar(Instant.now(clock)));
	}

	/** Desactivar, eliminar, cambiarle la contraseña o restablecerla: lo saca de todos lados. */
	@Transactional
	public void cerrarTodas(UUID usuarioId) {
		sesiones.revocarTodas(usuarioId, Instant.now(clock));
	}

	/** Cambié mi contraseña: se cierran mis otras sesiones (otro teléfono, otra compu); esta sigue. */
	@Transactional
	public void cerrarOtras(UUID usuarioId, UUID sesionActual) {
		sesiones.revocarOtras(usuarioId, sesionActual, Instant.now(clock));
	}

	private static UUID uuid(String valor) {
		if (valor == null) {
			return null;
		}
		try {
			return UUID.fromString(valor);
		} catch (IllegalArgumentException ex) {
			return null;
		}
	}

	/** La sesión como la ve el front, con la foto de perfil al día. */
	@Transactional(readOnly = true)
	public SesionResponse vista(UsuarioActual yo) {
		return SesionResponse.de(yo, usuarios.findById(yo.id()).map(Usuario::getFotoId).orElse(null));
	}
}
