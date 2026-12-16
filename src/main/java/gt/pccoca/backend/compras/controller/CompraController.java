package gt.pccoca.backend.compras.controller;

import gt.pccoca.backend.compras.dto.CompraRequest;
import gt.pccoca.backend.compras.dto.ReclamoResponse;
import gt.pccoca.backend.compras.dto.ResolverReclamoRequest;
import gt.pccoca.backend.compras.dto.ResultadoCompra;
import gt.pccoca.backend.compras.service.CompraService;
import gt.pccoca.backend.compras.service.ReclamoService;
import gt.pccoca.backend.shared.security.UsuarioActual;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Compras al proveedor y sus reclamos: solo Paola y Oscar, cada uno en sus categorías. */
@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('PAOLA', 'OSCAR')")
public class CompraController {

	private final CompraService compras;
	private final ReclamoService reclamos;

	public CompraController(CompraService compras, ReclamoService reclamos) {
		this.compras = compras;
		this.reclamos = reclamos;
	}

	@PostMapping("/compras")
	public ResponseEntity<ResultadoCompra> registrar(@AuthenticationPrincipal UsuarioActual yo,
			@RequestBody CompraRequest datos, @RequestHeader(name = "Idempotency-Key", required = false) String clave) {
		return ResponseEntity.status(HttpStatus.CREATED).body(compras.registrar(yo, datos, clave));
	}

	@PostMapping("/reclamos/{id}/resolver")
	public ReclamoResponse resolver(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@RequestBody ResolverReclamoRequest datos) {
		return reclamos.resolver(yo, id, datos);
	}
}
