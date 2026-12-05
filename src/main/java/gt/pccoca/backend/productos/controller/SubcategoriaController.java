package gt.pccoca.backend.productos.controller;

import gt.pccoca.backend.productos.dto.SubcategoriaRequest;
import gt.pccoca.backend.productos.dto.SubcategoriaResponse;
import gt.pccoca.backend.productos.service.ProductoService;
import gt.pccoca.backend.productos.service.SubcategoriaService;
import gt.pccoca.backend.shared.security.UsuarioActual;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Subcategorías de las categorías de cada quien (Paola: Librería y Varios; Oscar: Tecnología). */
@RestController
@RequestMapping("/api/v1/subcategorias")
@PreAuthorize("hasAnyRole('PAOLA', 'OSCAR')")
public class SubcategoriaController {

	private final SubcategoriaService subcategorias;

	public SubcategoriaController(SubcategoriaService subcategorias) {
		this.subcategorias = subcategorias;
	}

	@GetMapping
	public List<SubcategoriaResponse> listar(@AuthenticationPrincipal UsuarioActual yo, @RequestParam String categoria) {
		return subcategorias.listar(yo, ProductoService.categoriaValida(categoria));
	}

	@PostMapping
	public SubcategoriaService.Resultado administrar(@AuthenticationPrincipal UsuarioActual yo,
			@RequestBody SubcategoriaRequest datos) {
		return subcategorias.administrar(yo, datos);
	}
}
