package gt.pccoca.backend.usuarios.controller;

import gt.pccoca.backend.usuarios.dto.ActivoRequest;
import gt.pccoca.backend.usuarios.dto.CrearEmpleadoRequest;
import gt.pccoca.backend.usuarios.dto.EditarEmpleadoRequest;
import gt.pccoca.backend.usuarios.dto.NuevaContrasenaRequest;
import gt.pccoca.backend.usuarios.dto.SugerenciaUsuario;
import gt.pccoca.backend.usuarios.dto.UsuarioVista;
import gt.pccoca.backend.usuarios.service.EmpleadoService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Empleados: solo Oscar (los demás roles reciben 403). Las rutas usan el nombre de usuario, que es
 * único y nunca se reusa; la llave interna sigue siendo el UUID.
 */
@RestController
@RequestMapping("/api/v1/usuarios")
@PreAuthorize("hasRole('OSCAR')")
public class EmpleadoController {

	private final EmpleadoService empleados;

	public EmpleadoController(EmpleadoService empleados) {
		this.empleados = empleados;
	}

	@GetMapping
	public List<UsuarioVista> listar() {
		return empleados.listar();
	}

	@GetMapping("/sugerir")
	public SugerenciaUsuario sugerir(@RequestParam(defaultValue = "") String nombre) {
		return new SugerenciaUsuario(empleados.sugerirUsuario(nombre));
	}

	@PostMapping
	public ResponseEntity<UsuarioVista> crear(@RequestBody CrearEmpleadoRequest datos) {
		return ResponseEntity.status(HttpStatus.CREATED).body(empleados.crear(datos));
	}

	@PatchMapping("/{usuario}")
	public ResponseEntity<Void> editar(@PathVariable String usuario, @RequestBody EditarEmpleadoRequest datos) {
		empleados.editar(usuario, datos);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/{usuario}/activo")
	public ResponseEntity<Void> cambiarActivo(@PathVariable String usuario, @Valid @RequestBody ActivoRequest datos) {
		empleados.cambiarActivo(usuario, datos.activo());
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/{usuario}/contrasena")
	public ResponseEntity<Void> asignarContrasena(@PathVariable String usuario,
			@RequestBody NuevaContrasenaRequest datos) {
		empleados.asignarContrasena(usuario, datos.nueva(), datos.confirmar());
		return ResponseEntity.noContent().build();
	}

	@DeleteMapping("/{usuario}")
	public ResponseEntity<Void> eliminar(@PathVariable String usuario) {
		empleados.eliminar(usuario);
		return ResponseEntity.noContent().build();
	}
}
