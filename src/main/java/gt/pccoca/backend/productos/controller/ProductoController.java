package gt.pccoca.backend.productos.controller;

import gt.pccoca.backend.inventario.dto.EventoHistorial;
import gt.pccoca.backend.inventario.service.InventarioService;
import gt.pccoca.backend.inventario.service.StockService;
import gt.pccoca.backend.productos.dto.AbrirCajasRequest;
import gt.pccoca.backend.productos.dto.CambioPrecioResponse;
import gt.pccoca.backend.productos.dto.CodigoSugerido;
import gt.pccoca.backend.productos.dto.MermaRequest;
import gt.pccoca.backend.productos.dto.NuevoPrecioRequest;
import gt.pccoca.backend.productos.dto.ProductoRequest;
import gt.pccoca.backend.productos.dto.ProductoResponse;
import gt.pccoca.backend.productos.dto.ProductoVenta;
import gt.pccoca.backend.productos.entity.Presentacion;
import gt.pccoca.backend.productos.service.PrecioService;
import gt.pccoca.backend.productos.service.ProductoService;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.usuarios.dto.ActivoRequest;
import jakarta.validation.Valid;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Productos. Paola (Librería y Varios) y Oscar (Tecnología) los administran; el catálogo de venta
 * y abrir cajas los usa cualquiera con sesión. Crear y editar son multipart: parte {@code datos}
 * (JSON) y {@code foto} opcional; al editar, {@code quitarFoto=1} quita la actual.
 */
@RestController
@RequestMapping("/api/v1/productos")
public class ProductoController {

	private static final String ADMIN = "hasAnyRole('PAOLA', 'OSCAR')";

	private final ProductoService productos;
	private final StockService stock;
	private final PrecioService precios;
	private final InventarioService inventario;

	public ProductoController(ProductoService productos, StockService stock, PrecioService precios,
			InventarioService inventario) {
		this.productos = productos;
		this.stock = stock;
		this.precios = precios;
		this.inventario = inventario;
	}

	@GetMapping
	@PreAuthorize(ADMIN)
	public List<ProductoResponse> listar(@AuthenticationPrincipal UsuarioActual yo, @RequestParam String categoria) {
		return productos.listarAdmin(yo, ProductoService.categoriaValida(categoria));
	}

	/** Para vender (sin costo ni cantidades). Sin categoría: todos los activos. */
	@GetMapping("/venta")
	public List<ProductoVenta> venta(@RequestParam(required = false) String categoria) {
		return productos.catalogoVenta(categoria == null ? null : ProductoService.categoriaValida(categoria));
	}

	@GetMapping("/sugerir-codigo")
	@PreAuthorize(ADMIN)
	public CodigoSugerido sugerirCodigo(@AuthenticationPrincipal UsuarioActual yo, @RequestParam String categoria) {
		return new CodigoSugerido(productos.sugerirCodigo(yo, ProductoService.categoriaValida(categoria)));
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@PreAuthorize(ADMIN)
	public ResponseEntity<ProductoResponse> crear(@AuthenticationPrincipal UsuarioActual yo,
			@RequestPart("datos") ProductoRequest datos, @RequestPart(name = "foto", required = false) MultipartFile foto,
			@RequestParam(defaultValue = "0") String confirmado) {
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(productos.crear(yo, datos, bytes(foto), "1".equals(confirmado)));
	}

	@PatchMapping(path = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@PreAuthorize(ADMIN)
	public ProductoResponse editar(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@RequestPart("datos") ProductoRequest datos, @RequestPart(name = "foto", required = false) MultipartFile foto,
			@RequestParam(defaultValue = "0") String quitarFoto, @RequestParam(defaultValue = "0") String confirmado) {
		return productos.editar(yo, id, datos, bytes(foto), "1".equals(quitarFoto), "1".equals(confirmado));
	}

	@PostMapping("/{id}/activo")
	@PreAuthorize(ADMIN)
	public ProductoResponse cambiarActivo(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@Valid @RequestBody ActivoRequest datos) {
		return productos.cambiarActivo(yo, id, datos.activo());
	}

	@PostMapping("/{id}/abrir-paquete")
	public ProductoVenta abrirCajas(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@RequestBody(required = false) AbrirCajasRequest datos) {
		int cantidad = datos == null ? 1 : Objects.requireNonNullElse(datos.cantidad(), 1);
		return stock.abrirCajas(yo, id, cantidad);
	}

	@GetMapping("/{id}/historial")
	@PreAuthorize(ADMIN)
	public List<EventoHistorial> historial(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id) {
		return inventario.historial(yo, id);
	}

	@PostMapping("/{id}/merma")
	@PreAuthorize(ADMIN)
	public ProductoResponse merma(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@Valid @RequestBody MermaRequest datos) {
		return stock.merma(yo, id, Presentacion.desde(datos.presentacion()), datos.cantidad(), datos.motivo().strip());
	}

	@PostMapping("/{id}/precio")
	@PreAuthorize(ADMIN)
	public CambioPrecioResponse cambiarPrecio(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@Valid @RequestBody NuevoPrecioRequest datos) {
		return precios.cambiar(yo, id, Presentacion.desde(datos.presentacion()), datos.precio(),
				"al_acabarse".equals(datos.cuando()));
	}

	@DeleteMapping("/{id}/precio")
	@PreAuthorize(ADMIN)
	public ProductoResponse cancelarPrecioProgramado(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id) {
		return precios.cancelarProgramado(yo, id);
	}

	private static byte[] bytes(MultipartFile archivo) {
		if (archivo == null || archivo.isEmpty()) {
			return null;
		}
		try {
			return archivo.getBytes();
		} catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}
}
