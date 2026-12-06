package gt.pccoca.backend.devoluciones.controller;

import gt.pccoca.backend.devoluciones.dto.DevolucionRequest;
import gt.pccoca.backend.devoluciones.dto.DevolucionResponse;
import gt.pccoca.backend.devoluciones.dto.ResultadoDevolucion;
import gt.pccoca.backend.devoluciones.dto.VentaParaDevolucion;
import gt.pccoca.backend.devoluciones.service.DevolucionService;
import gt.pccoca.backend.shared.security.UsuarioActual;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Devoluciones: las registra el empleado; Paola y Oscar ven las de sus categorías. */
@RestController
@RequestMapping("/api/v1/devoluciones")
public class DevolucionController {

	private final DevolucionService devoluciones;

	public DevolucionController(DevolucionService devoluciones) {
		this.devoluciones = devoluciones;
	}

	@GetMapping
	public List<DevolucionResponse> listar(@AuthenticationPrincipal UsuarioActual yo) {
		return devoluciones.listar(yo);
	}

	/** ?numero=000245 (también 245 o "No. 000245"). */
	@GetMapping("/venta")
	@PreAuthorize("hasRole('EMPLEADO')")
	public VentaParaDevolucion buscarVenta(@RequestParam(defaultValue = "") String numero) {
		return devoluciones.buscarVenta(numero);
	}

	/** Con la misma Idempotency-Key, el doble clic no la registra dos veces. */
	@PostMapping
	@PreAuthorize("hasRole('EMPLEADO')")
	public ResponseEntity<ResultadoDevolucion> registrar(@AuthenticationPrincipal UsuarioActual yo,
			@RequestBody DevolucionRequest datos, @RequestHeader(name = "Idempotency-Key", required = false) String clave) {
		return ResponseEntity.status(HttpStatus.CREATED).body(devoluciones.registrar(yo, datos, clave));
	}
}
