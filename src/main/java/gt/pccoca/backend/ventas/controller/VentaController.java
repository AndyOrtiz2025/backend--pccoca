package gt.pccoca.backend.ventas.controller;

import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.ventas.dto.ResultadoVenta;
import gt.pccoca.backend.ventas.dto.RevisarValeRequest;
import gt.pccoca.backend.ventas.dto.ValeRevisado;
import gt.pccoca.backend.ventas.dto.VentaRequest;
import gt.pccoca.backend.ventas.service.VentaService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Ventas: solo desde la vista Empleado (Paola y Oscar no venden desde su panel). */
@RestController
@RequestMapping("/api/v1/ventas")
@PreAuthorize("hasRole('EMPLEADO')")
public class VentaController {

	private final VentaService ventas;

	public VentaController(VentaService ventas) {
		this.ventas = ventas;
	}

	/** Confirmar el carrito. Con la misma Idempotency-Key, el doble clic no registra dos veces. */
	@PostMapping
	public ResultadoVenta registrar(@AuthenticationPrincipal UsuarioActual yo, @RequestBody VentaRequest datos,
			@RequestHeader(name = "Idempotency-Key", required = false) String clave) {
		return ventas.registrar(yo, datos, clave);
	}

	/** ¿Se puede dar este vale? Solo responde sí o no y el nuevo total. */
	@PostMapping("/vale")
	public ValeRevisado revisarVale(@RequestBody RevisarValeRequest datos) {
		return ventas.revisarVale(datos);
	}
}
