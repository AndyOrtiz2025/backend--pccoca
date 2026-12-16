package gt.pccoca.backend.catalogos.controller;

import gt.pccoca.backend.catalogos.dto.ModuloRequest;
import gt.pccoca.backend.catalogos.dto.ModuloResponse;
import gt.pccoca.backend.catalogos.dto.ServicioRequest;
import gt.pccoca.backend.catalogos.dto.ServicioResponse;
import gt.pccoca.backend.catalogos.dto.TramiteRequest;
import gt.pccoca.backend.catalogos.dto.TramiteResponse;
import gt.pccoca.backend.catalogos.service.ServicioService;
import gt.pccoca.backend.catalogos.service.TramiteService;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.usuarios.dto.ActivoRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Catálogos: trámites (los administra Paola) y servicios técnicos (los administra Oscar). El
 * empleado ve lo activo para registrar entradas.
 */
@RestController
@RequestMapping("/api/v1")
public class CatalogoController {

	private static final String PAOLA = "hasRole('PAOLA')";
	private static final String OSCAR = "hasRole('OSCAR')";

	private final TramiteService tramites;
	private final ServicioService servicios;

	public CatalogoController(TramiteService tramites, ServicioService servicios) {
		this.tramites = tramites;
		this.servicios = servicios;
	}

	// ─── Trámites ───

	@GetMapping("/tramites/modulos")
	public List<ModuloResponse> modulos() {
		return tramites.modulos();
	}

	@GetMapping("/tramites")
	public List<TramiteResponse> tramitesActivos() {
		return tramites.activos();
	}

	@GetMapping("/tramites/admin")
	@PreAuthorize(PAOLA)
	public List<TramiteResponse> tramitesAdmin() {
		return tramites.todos();
	}

	@PostMapping("/tramites")
	@PreAuthorize(PAOLA)
	public ResponseEntity<TramiteResponse> crearTramite(@RequestBody TramiteRequest datos) {
		return ResponseEntity.status(HttpStatus.CREATED).body(tramites.crear(datos));
	}

	@PatchMapping("/tramites/{id}")
	@PreAuthorize(PAOLA)
	public TramiteResponse editarTramite(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@RequestBody TramiteRequest datos) {
		return tramites.editar(yo, id, datos);
	}

	@PostMapping("/tramites/{id}/activo")
	@PreAuthorize(PAOLA)
	public ResponseEntity<Void> activoTramite(@PathVariable UUID id, @Valid @RequestBody ActivoRequest datos) {
		tramites.cambiarActivo(id, datos.activo());
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/tramites/modulos")
	@PreAuthorize(PAOLA)
	public ResponseEntity<ModuloResponse> crearModulo(@RequestBody ModuloRequest datos) {
		return ResponseEntity.status(HttpStatus.CREATED).body(tramites.crearModulo(datos));
	}

	@PatchMapping("/tramites/modulos/{id}")
	@PreAuthorize(PAOLA)
	public ModuloResponse editarModulo(@PathVariable UUID id, @RequestBody ModuloRequest datos) {
		return tramites.editarModulo(id, datos);
	}

	@DeleteMapping("/tramites/modulos/{id}")
	@PreAuthorize(PAOLA)
	public ResponseEntity<Void> eliminarModulo(@PathVariable UUID id) {
		tramites.eliminarModulo(id);
		return ResponseEntity.noContent().build();
	}

	// ─── Servicios ───

	/** Lo que ve el empleado (y Oscar). Paola no tiene acceso a los servicios. */
	@GetMapping("/servicios")
	@PreAuthorize("hasAnyRole('EMPLEADO', 'OSCAR')")
	public List<ServicioResponse> serviciosActivos() {
		return servicios.activos();
	}

	@GetMapping("/servicios/admin")
	@PreAuthorize(OSCAR)
	public List<ServicioResponse> serviciosAdmin() {
		return servicios.todos();
	}

	@PostMapping("/servicios")
	@PreAuthorize(OSCAR)
	public ResponseEntity<ServicioResponse> crearServicio(@RequestBody ServicioRequest datos) {
		return ResponseEntity.status(HttpStatus.CREATED).body(servicios.crear(datos));
	}

	@PatchMapping("/servicios/{id}")
	@PreAuthorize(OSCAR)
	public ServicioResponse editarServicio(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@RequestBody ServicioRequest datos) {
		return servicios.editar(yo, id, datos);
	}

	@PostMapping("/servicios/{id}/activo")
	@PreAuthorize(OSCAR)
	public ResponseEntity<Void> activoServicio(@PathVariable UUID id, @Valid @RequestBody ActivoRequest datos) {
		servicios.cambiarActivo(id, datos.activo());
		return ResponseEntity.noContent().build();
	}
}
