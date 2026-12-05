package gt.pccoca.backend.inventario.controller;

import gt.pccoca.backend.inventario.dto.Inventario;
import gt.pccoca.backend.inventario.service.InventarioService;
import gt.pccoca.backend.shared.security.UsuarioActual;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inventario")
public class InventarioController {

	private final InventarioService inventario;

	public InventarioController(InventarioService inventario) {
		this.inventario = inventario;
	}

	/** Inventario de quien lo pide: Paola (Librería y Varios) u Oscar (Tecnología). */
	@GetMapping
	@PreAuthorize("hasAnyRole('PAOLA', 'OSCAR')")
	public Inventario obtener(@AuthenticationPrincipal UsuarioActual yo) {
		return inventario.inventario(yo);
	}
}
