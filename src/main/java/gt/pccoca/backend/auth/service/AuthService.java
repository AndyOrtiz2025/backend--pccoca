package gt.pccoca.backend.auth.service;

import gt.pccoca.backend.auth.dto.LoginRequest;
import gt.pccoca.backend.auth.dto.LoginResponse;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.security.LimiteIntentos;
import gt.pccoca.backend.usuarios.entity.Usuario;
import gt.pccoca.backend.usuarios.repository.UsuarioRepository;
import gt.pccoca.backend.usuarios.service.ReglasUsuario;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Entrar al sistema. Cualquier fallo responde igual ("Usuario o contraseña incorrectos"), para no
 * revelar si el usuario existe, si el perfil no coincide o si está desactivado.
 *
 * <p>Límite de intentos en 15 minutos: 5 por usuario y {@value #MAX_POR_IP} por IP (más alto porque
 * todo el negocio sale a internet con la misma IP). Los usuarios que existen guardan sus fallos en
 * la base; los que no existen, en memoria, para que la respuesta sea la misma.
 */
@Service
public class AuthService {

	public static final int MAX_POR_USUARIO = 5;
	public static final int MAX_POR_IP = 20;

	public static final String CODIGO_CREDENCIALES = "CREDENCIALES_INVALIDAS";
	public static final String MSG_CREDENCIALES = "Usuario o contraseña incorrectos";
	public static final String CODIGO_DEMASIADOS = "DEMASIADOS_INTENTOS";
	public static final String MSG_DEMASIADOS = "Demasiados intentos. Espera 15 minutos e intenta de nuevo.";

	private final UsuarioRepository usuarios;
	private final SesionService sesiones;
	private final PasswordEncoder encoder;
	private final LimiteIntentos limite;
	private final Clock clock;
	/** Para tardar lo mismo cuando el usuario no existe. */
	private final String hashFicticio;

	public AuthService(UsuarioRepository usuarios, SesionService sesiones, PasswordEncoder encoder,
			LimiteIntentos limite, Clock clock) {
		this.usuarios = usuarios;
		this.sesiones = sesiones;
		this.encoder = encoder;
		this.limite = limite;
		this.clock = clock;
		this.hashFicticio = encoder.encode("no-existe-este-usuario-1");
	}

	@Transactional(noRollbackFor = BusinessException.class)
	public LoginResponse entrar(LoginRequest datos, String ip) {
		Instant ahora = Instant.now(clock);
		String claveIp = "login-ip:" + ip;
		String nombre = datos.usuario().strip().toLowerCase(Locale.ROOT);
		String claveUsuario = "login-usuario:" + nombre;
		Optional<Usuario> encontrado = usuarios.findByUsuario(nombre);

		boolean bloqueado = limite.bloqueado(claveIp, MAX_POR_IP) || encontrado
				.map(u -> u.getBloqueadoHasta() != null && ahora.isBefore(u.getBloqueadoHasta()))
				.orElseGet(() -> limite.bloqueado(claveUsuario, MAX_POR_USUARIO));
		if (bloqueado) {
			throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, CODIGO_DEMASIADOS, MSG_DEMASIADOS);
		}

		// Se verifica la contraseña aunque el usuario no exista o el perfil no coincida: tarda lo mismo.
		boolean contrasenaOk = verificar(datos.password(), encontrado.map(Usuario::getContrasenaHash).orElse(hashFicticio));
		boolean perfilOk = encontrado.isPresent() && encontrado.get().getRol().valor().equals(datos.perfil());
		if (encontrado.isEmpty() || !contrasenaOk || !perfilOk || !encontrado.get().estaActivo()) {
			limite.registrar(claveIp);
			encontrado.ifPresentOrElse(u -> registrarFallo(u, ahora), () -> limite.registrar(claveUsuario));
			throw new BusinessException(HttpStatus.UNAUTHORIZED, CODIGO_CREDENCIALES, MSG_CREDENCIALES);
		}

		Usuario usuario = encontrado.get();
		usuario.setIntentosFallidos(0);
		usuario.setBloqueadoHasta(null);
		usuario.setUltimoIngreso(ahora);
		limite.limpiar(claveIp);
		SesionService.SesionNueva sesion = sesiones.abrir(usuario);
		return new LoginResponse(sesion.token(), sesion.vence());
	}

	private void registrarFallo(Usuario usuario, Instant ahora) {
		int fallos = usuario.getIntentosFallidos() + 1;
		if (fallos >= MAX_POR_USUARIO) {
			usuario.setBloqueadoHasta(ahora.plus(LimiteIntentos.VENTANA));
			fallos = 0;
		}
		usuario.setIntentosFallidos(fallos);
	}

	private boolean verificar(String contrasena, String hash) {
		// BCrypt no acepta más de 72 bytes: se compara algo cualquiera para tardar lo mismo.
		boolean muyLarga = contrasena.getBytes(StandardCharsets.UTF_8).length > ReglasUsuario.MAX_BYTES_BCRYPT;
		boolean coincide = encoder.matches(muyLarga ? "x" : contrasena, hash);
		return coincide && !muyLarga;
	}
}
