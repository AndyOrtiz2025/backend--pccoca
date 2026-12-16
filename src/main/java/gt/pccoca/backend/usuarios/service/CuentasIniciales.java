package gt.pccoca.backend.usuarios.service;

import gt.pccoca.backend.shared.security.Rol;
import gt.pccoca.backend.usuarios.entity.Usuario;
import gt.pccoca.backend.usuarios.repository.UsuarioRepository;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Crea las cuentas de Paola y Oscar la primera vez que el sistema arranca en producción, con las
 * contraseñas de PAOLA_CONTRASENA_INICIAL y OSCAR_CONTRASENA_INICIAL. Si la cuenta ya existe (o la
 * variable está vacía) no hace nada, así que se puede dejar puesta sin peligro. Los empleados los
 * crea Oscar desde Usuarios.
 */
@Component
public class CuentasIniciales implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(CuentasIniciales.class);

	private final UsuarioRepository usuarios;
	private final PasswordEncoder encoder;
	private final String correoPaola;
	private final String contrasenaPaola;
	private final String correoOscar;
	private final String contrasenaOscar;

	public CuentasIniciales(UsuarioRepository usuarios, PasswordEncoder encoder,
			@Value("${pccoca.inicial.paola.correo:}") String correoPaola,
			@Value("${pccoca.inicial.paola.contrasena:}") String contrasenaPaola,
			@Value("${pccoca.inicial.oscar.correo:}") String correoOscar,
			@Value("${pccoca.inicial.oscar.contrasena:}") String contrasenaOscar) {
		this.usuarios = usuarios;
		this.encoder = encoder;
		this.correoPaola = correoPaola;
		this.contrasenaPaola = contrasenaPaola;
		this.correoOscar = correoOscar;
		this.contrasenaOscar = contrasenaOscar;
	}

	@Override
	public void run(ApplicationArguments args) {
		crear(Rol.PAOLA, "paola", "Paola", correoPaola, contrasenaPaola);
		crear(Rol.OSCAR, "oscar", "Oscar", correoOscar, contrasenaOscar);
	}

	/** true si la creó. Una contraseña que no cumple las reglas detiene el arranque con el motivo. */
	@Transactional
	public boolean crear(Rol rol, String usuario, String nombre, String correo, String contrasena) {
		if (contrasena == null || contrasena.isEmpty() || usuarios.existsByRol(rol) || usuarios.existsByUsuario(usuario)) {
			return false;
		}
		String problema = ReglasUsuario.problemaContrasena(contrasena);
		if (problema != null) {
			throw new IllegalStateException("La contraseña inicial de " + nombre + " no sirve: " + problema);
		}
		Usuario cuenta = new Usuario(usuario, nombre, rol, encoder.encode(contrasena));
		if (correo != null && !correo.isBlank()) {
			cuenta.setCorreo(correo.strip().toLowerCase(Locale.ROOT));
		}
		usuarios.save(cuenta);
		log.info("Cuenta inicial creada: {}", usuario);
		return true;
	}
}
