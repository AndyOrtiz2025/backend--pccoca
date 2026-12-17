package gt.pccoca.backend.usuarios.service;

import gt.pccoca.backend.auth.service.SesionService;
import gt.pccoca.backend.productos.service.ImagenService;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.usuarios.dto.PerfilRequest;
import gt.pccoca.backend.usuarios.dto.UsuarioVista;
import gt.pccoca.backend.usuarios.entity.Usuario;
import gt.pccoca.backend.usuarios.repository.UsuarioRepository;
import java.util.Locale;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Mi perfil (Paola y Oscar): nombre, correo para recuperar la contraseña, teléfono, foto y contraseña. */
@Service
public class PerfilService {

	public static final String CODIGO_CORREO_USADO = "CORREO_EN_USO";
	public static final String CODIGO_CONTRASENA_ACTUAL = "CONTRASENA_ACTUAL_INCORRECTA";
	public static final String CODIGO_CONTRASENA_IGUAL = "CONTRASENA_IGUAL";

	private final UsuarioRepository usuarios;
	private final SesionService sesiones;
	private final PasswordEncoder encoder;
	private final ImagenService fotos;

	public PerfilService(UsuarioRepository usuarios, SesionService sesiones, PasswordEncoder encoder,
			ImagenService fotos) {
		this.usuarios = usuarios;
		this.sesiones = sesiones;
		this.encoder = encoder;
		this.fotos = fotos;
	}

	@Transactional(readOnly = true)
	public UsuarioVista obtener(UsuarioActual yo) {
		return UsuarioVista.de(cuenta(yo));
	}

	@Transactional
	public void editar(UsuarioActual yo, PerfilRequest datos) {
		Usuario cuenta = cuenta(yo);
		String nombre = ReglasUsuario.normalizarNombre(datos.nombre());
		String telefono = ReglasUsuario.normalizarTelefono(datos.telefono());
		String correo = datos.correo().strip().toLowerCase(Locale.ROOT);
		usuarios.findByCorreoIgnoreCase(correo)
				.filter(otro -> !otro.getId().equals(cuenta.getId()))
				.ifPresent(otro -> {
					throw BusinessException.conflict(CODIGO_CORREO_USADO, "Ese correo ya lo usa otra cuenta");
				});
		cuenta.setNombre(nombre);
		cuenta.setCorreo(correo);
		cuenta.setTelefono(telefono);
	}

	/** Pide la actual. Se cierran mis otras sesiones (otro teléfono, otra compu); esta sigue abierta. */
	@Transactional
	public void cambiarContrasena(UsuarioActual yo, String actual, String nueva, String confirmar) {
		Usuario cuenta = cuenta(yo);
		if (!encoder.matches(actual, cuenta.getContrasenaHash())) {
			throw BusinessException.conflict(CODIGO_CONTRASENA_ACTUAL, "La contraseña actual no es correcta");
		}
		if (actual.equals(nueva)) {
			throw BusinessException.conflict(CODIGO_CONTRASENA_IGUAL, "La nueva debe ser distinta a la actual");
		}
		ReglasUsuario.validarNueva(nueva, confirmar);
		cuenta.setContrasenaHash(encoder.encode(nueva));
		sesiones.cerrarOtras(cuenta.getId(), yo.sesionId());
	}

	/** Pone o cambia la foto (JPG, PNG o WebP de hasta 2 MB). La anterior se borra. */
	@Transactional
	public UsuarioVista cambiarFoto(UsuarioActual yo, byte[] foto) {
		Usuario cuenta = cuenta(yo);
		UUID anterior = cuenta.getFotoId();
		cuenta.setFotoId(fotos.guardar(foto));
		fotos.borrarDespues(anterior);
		return UsuarioVista.de(cuenta);
	}

	@Transactional
	public UsuarioVista quitarFoto(UsuarioActual yo) {
		Usuario cuenta = cuenta(yo);
		UUID anterior = cuenta.getFotoId();
		cuenta.setFotoId(null);
		fotos.borrarDespues(anterior);
		return UsuarioVista.de(cuenta);
	}

	private Usuario cuenta(UsuarioActual yo) {
		return usuarios.findById(yo.id()).orElseThrow(BusinessException::forbidden);
	}
}
