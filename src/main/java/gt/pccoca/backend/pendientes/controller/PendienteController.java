package gt.pccoca.backend.pendientes.controller;

import gt.pccoca.backend.pendientes.dto.CargoRequest;
import gt.pccoca.backend.pendientes.dto.CargoResponse;
import gt.pccoca.backend.pendientes.dto.CuentaRequest;
import gt.pccoca.backend.pendientes.dto.CuentaResponse;
import gt.pccoca.backend.pendientes.dto.DetalleCuenta;
import gt.pccoca.backend.pendientes.dto.PagoRequest;
import gt.pccoca.backend.pendientes.dto.ResultadoPago;
import gt.pccoca.backend.pendientes.dto.ResumenCuenta;
import gt.pccoca.backend.pendientes.dto.ResumenPendientes;
import gt.pccoca.backend.pendientes.service.PendienteService;
import gt.pccoca.backend.shared.security.UsuarioActual;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Pendientes (fiado): el empleado registra; Paola solo lee; Oscar no tiene acceso. */
@RestController
@RequestMapping("/api/v1/cuentas")
@PreAuthorize("hasRole('EMPLEADO')")
public class PendienteController {

	private static final String CLAVE = "Idempotency-Key";

	private final PendienteService pendientes;

	public PendienteController(PendienteService pendientes) {
		this.pendientes = pendientes;
	}

	@GetMapping
	@PreAuthorize("hasAnyRole('EMPLEADO', 'PAOLA')")
	public List<ResumenCuenta> listar() {
		return pendientes.listar();
	}

	@GetMapping("/resumen")
	@PreAuthorize("hasRole('PAOLA')")
	public ResumenPendientes resumen() {
		return pendientes.resumen();
	}

	@GetMapping("/{id}")
	@PreAuthorize("hasAnyRole('EMPLEADO', 'PAOLA')")
	public DetalleCuenta detalle(@PathVariable UUID id) {
		return pendientes.detalle(id);
	}

	@PostMapping
	public ResponseEntity<CuentaResponse> crear(@RequestBody CuentaRequest datos) {
		return ResponseEntity.status(HttpStatus.CREATED).body(pendientes.crear(datos));
	}

	@PatchMapping("/{id}")
	public CuentaResponse editar(@PathVariable UUID id, @RequestBody CuentaRequest datos) {
		return pendientes.editar(id, datos);
	}

	@DeleteMapping("/{id}")
	public ResponseEntity<Void> eliminar(@PathVariable UUID id) {
		pendientes.eliminar(id);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/{id}/cargos")
	public ResponseEntity<CargoResponse> agregarCargo(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@RequestBody CargoRequest datos) {
		return ResponseEntity.status(HttpStatus.CREATED).body(pendientes.agregarCargo(yo, id, datos));
	}

	@PatchMapping("/{id}/cargos/{cargoId}")
	public CargoResponse editarCargo(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@PathVariable UUID cargoId, @RequestBody CargoRequest datos) {
		return pendientes.editarCargo(yo, id, cargoId, datos);
	}

	/** Con la misma Idempotency-Key, el doble clic no registra dos veces. */
	@PostMapping("/{id}/abonos")
	public ResultadoPago abonar(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@RequestBody PagoRequest datos, @RequestHeader(name = CLAVE, required = false) String clave) {
		return pendientes.abonar(yo, id, datos, clave);
	}

	@PostMapping("/{id}/pagar-cargos")
	public ResultadoPago pagarCargos(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@RequestBody PagoRequest datos, @RequestHeader(name = CLAVE, required = false) String clave) {
		return pendientes.pagarCargos(yo, id, datos, clave);
	}
}
