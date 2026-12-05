package gt.pccoca.backend.usuarios.service;

import gt.pccoca.backend.auth.service.SesionService;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.security.Rol;
import gt.pccoca.backend.usuarios.dto.CrearEmpleadoRequest;
import gt.pccoca.backend.usuarios.dto.EditarEmpleadoRequest;
import gt.pccoca.backend.usuarios.dto.UsuarioVista;
import gt.pccoca.backend.usuarios.entity.EstadoUsuario;
import gt.pccoca.backend.usuarios.entity.Usuario;
import gt.pccoca.backend.usuarios.repository.UsuarioRepository;
import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Empleados (solo Oscar). Desactivar, cambiarle la contraseña o eliminar a alguien cierra todas
 * sus sesiones. Eliminar no borra el registro: queda para el historial y su usuario reservado.
 */
@Service
public class EmpleadoService {

	public static final String CODIGO_USUARIO_EXISTE = "USUARIO_EXISTE";

	private final UsuarioRepository usuarios;
	private final SesionService sesiones;
	private final PasswordEncoder encoder;

	public EmpleadoService(UsuarioRepository usuarios, SesionService sesiones, PasswordEncoder encoder) {
		this.usuarios = usuarios;
		this.sesiones = sesiones;
		this.encoder = encoder;
	}

	@Transactional(readOnly = true)
	public List<UsuarioVista> listar() {
		Collator espanol = Collator.getInstance(Locale.forLanguageTag("es"));
		return usuarios.findByRolAndEstadoNot(Rol.EMPLEADO, EstadoUsuario.ELIMINADO).stream()
				.sorted(Comparator.comparing(Usuario::getNombre, espanol))
				.map(UsuarioVista::de)
				.toList();
	}

	@Transactional(readOnly = true)
	public String sugerirUsuario(String nombre) {
		return ReglasUsuario.sugerirUsuario(nombre, usuarios::existsByUsuario);
	}

	@Transactional
	public UsuarioVista crear(CrearEmpleadoRequest datos) {
		String nombre = ReglasUsuario.normalizarNombre(datos.nombre());
		String usuario = ReglasUsuario.normalizarUsuario(datos.usuario());
		String telefono = ReglasUsuario.normalizarTelefono(datos.telefono());
		ReglasUsuario.validarNueva(datos.nueva(), datos.confirmar());

		usuarios.findByUsuario(usuario).ifPresent(existente -> {
			throw BusinessException.conflict(CODIGO_USUARIO_EXISTE,
					existente.getEstado() == EstadoUsuario.ELIMINADO
							? "El usuario " + usuario + " fue de un empleado eliminado: elige otro"
							: "El usuario " + usuario + " ya existe");
		});
		Usuario nuevo = new Usuario(usuario, nombre, Rol.EMPLEADO, encoder.encode(datos.nueva()));
		nuevo.setTelefono(telefono);
		return UsuarioVista.de(usuarios.save(nuevo));
	}

	@Transactional
	public void editar(String usuario, EditarEmpleadoRequest datos) {
		Usuario empleado = empleado(usuario);
		empleado.setNombre(ReglasUsuario.normalizarNombre(datos.nombre()));
		empleado.setTelefono(ReglasUsuario.normalizarTelefono(datos.telefono()));
	}

	/** Contraseña nueva sin pedir la actual (el empleado la olvidó). Sus sesiones abiertas se cierran. */
	@Transactional
	public void asignarContrasena(String usuario, String nueva, String confirmar) {
		ReglasUsuario.validarNueva(nueva, confirmar);
		Usuario empleado = empleado(usuario);
		empleado.setContrasenaHash(encoder.encode(nueva));
		empleado.setIntentosFallidos(0);
		empleado.setBloqueadoHasta(null);
		sesiones.cerrarTodas(empleado.getId());
	}

	/** Desactivado no entra (y si estaba dentro, lo saca). Se puede reactivar. */
	@Transactional
	public void cambiarActivo(String usuario, boolean activo) {
		Usuario empleado = empleado(usuario);
		if (empleado.estaActivo() == activo) {
			return;
		}
		empleado.setEstado(activo ? EstadoUsuario.ACTIVO : EstadoUsuario.INACTIVO);
		if (!activo) {
			sesiones.cerrarTodas(empleado.getId());
		}
	}

	/**
	 * Sus ventas y fiados conservan "Atendió: Luis" porque ese nombre se guarda en cada registro;
	 * el usuario queda reservado para no mezclar historiales.
	 */
	@Transactional
	public void eliminar(String usuario) {
		Usuario empleado = empleado(usuario);
		empleado.setEstado(EstadoUsuario.ELIMINADO);
		sesiones.cerrarTodas(empleado.getId());
	}

	private Usuario empleado(String usuario) {
		String nombre = usuario == null ? "" : usuario.strip().toLowerCase(Locale.ROOT);
		return usuarios.findByUsuario(nombre)
				.filter(u -> u.getRol() == Rol.EMPLEADO && u.getEstado() != EstadoUsuario.ELIMINADO)
				.orElseThrow(() -> BusinessException.notFound("Ese empleado no existe"));
	}
}
