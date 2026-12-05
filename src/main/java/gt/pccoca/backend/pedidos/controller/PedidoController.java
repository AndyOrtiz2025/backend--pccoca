package gt.pccoca.backend.pedidos.controller;

import gt.pccoca.backend.pedidos.dto.EstadoRespuesta;
import gt.pccoca.backend.pedidos.dto.PedidoRequest;
import gt.pccoca.backend.pedidos.dto.PedidoResponse;
import gt.pccoca.backend.pedidos.dto.PendienteAnterior;
import gt.pccoca.backend.pedidos.dto.RecibirPedidoRequest;
import gt.pccoca.backend.pedidos.dto.ResultadoRecepcion;
import gt.pccoca.backend.pedidos.dto.ResumenPedido;
import gt.pccoca.backend.pedidos.service.PedidoService;
import gt.pccoca.backend.shared.security.UsuarioActual;
import java.util.List;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Pedidos al proveedor: solo Paola y Oscar, cada uno los suyos. */
@RestController
@RequestMapping("/api/v1/pedidos")
@PreAuthorize("hasAnyRole('PAOLA', 'OSCAR')")
public class PedidoController {

	private final PedidoService pedidos;

	public PedidoController(PedidoService pedidos) {
		this.pedidos = pedidos;
	}

	@GetMapping
	public List<ResumenPedido> listar(@AuthenticationPrincipal UsuarioActual yo) {
		return pedidos.listar(yo);
	}

	/** Lo que falta de pedidos anteriores a ese proveedor. */
	@GetMapping("/pendientes")
	public List<PendienteAnterior> pendientes(@AuthenticationPrincipal UsuarioActual yo,
			@RequestParam UUID proveedorId, @RequestParam(required = false) UUID excepto) {
		return pedidos.pendientesAnteriores(yo, proveedorId, excepto);
	}

	@GetMapping("/{id}")
	public PedidoResponse detalle(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id) {
		return pedidos.detalle(yo, id);
	}

	@PostMapping
	public ResponseEntity<PedidoResponse> crear(@AuthenticationPrincipal UsuarioActual yo,
			@RequestBody PedidoRequest datos) {
		return ResponseEntity.status(HttpStatus.CREATED).body(pedidos.crear(yo, datos));
	}

	@PatchMapping("/{id}")
	public PedidoResponse editar(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@RequestBody PedidoRequest datos) {
		return pedidos.editar(yo, id, datos);
	}

	@PostMapping("/{id}/recibir")
	public ResultadoRecepcion recibir(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@RequestBody RecibirPedidoRequest datos,
			@RequestHeader(name = "Idempotency-Key", required = false) String clave) {
		return pedidos.recibir(yo, id, datos, clave);
	}

	@PostMapping("/{id}/cerrar")
	public EstadoRespuesta cerrar(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id) {
		return pedidos.cerrar(yo, id);
	}
}
