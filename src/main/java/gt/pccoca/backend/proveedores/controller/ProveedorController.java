package gt.pccoca.backend.proveedores.controller;

import gt.pccoca.backend.proveedores.dto.DetalleProveedor;
import gt.pccoca.backend.proveedores.dto.ProductoDeProveedor;
import gt.pccoca.backend.proveedores.dto.ProveedorRequest;
import gt.pccoca.backend.proveedores.dto.ProveedorResponse;
import gt.pccoca.backend.proveedores.dto.ResumenProveedor;
import gt.pccoca.backend.proveedores.service.ProveedorService;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.usuarios.dto.ActivoRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Proveedores: solo Paola y Oscar, cada uno los que surten sus categorías. */
@RestController
@RequestMapping("/api/v1/proveedores")
@PreAuthorize("hasAnyRole('PAOLA', 'OSCAR')")
public class ProveedorController {

	private final ProveedorService proveedores;

	public ProveedorController(ProveedorService proveedores) {
		this.proveedores = proveedores;
	}

	/** Los activos (para elegir en el producto y en las compras). */
	@GetMapping
	public List<ProveedorResponse> activos(@AuthenticationPrincipal UsuarioActual yo) {
		return proveedores.activos(yo);
	}

	@GetMapping("/resumen")
	public List<ResumenProveedor> resumen(@AuthenticationPrincipal UsuarioActual yo) {
		return proveedores.resumen(yo);
	}

	@GetMapping("/productos")
	public Map<UUID, List<ProductoDeProveedor>> productos(@AuthenticationPrincipal UsuarioActual yo) {
		return proveedores.productosPorProveedor(yo);
	}

	@GetMapping("/{id}")
	public DetalleProveedor detalle(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id) {
		return proveedores.detalle(yo, id);
	}

	@PostMapping
	public ResponseEntity<ProveedorResponse> crear(@AuthenticationPrincipal UsuarioActual yo,
			@RequestBody ProveedorRequest datos) {
		return ResponseEntity.status(HttpStatus.CREATED).body(proveedores.crear(yo, datos));
	}

	@PatchMapping("/{id}")
	public ProveedorResponse editar(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@RequestBody ProveedorRequest datos) {
		return proveedores.editar(yo, id, datos);
	}

	@PostMapping("/{id}/activo")
	public ResponseEntity<Void> cambiarActivo(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@Valid @RequestBody ActivoRequest datos) {
		proveedores.cambiarActivo(yo, id, datos.activo());
		return ResponseEntity.noContent().build();
	}
}
