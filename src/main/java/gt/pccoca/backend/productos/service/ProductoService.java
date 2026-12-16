package gt.pccoca.backend.productos.service;

import gt.pccoca.backend.productos.dto.ProductoParecido;
import gt.pccoca.backend.productos.dto.ProductoRequest;
import gt.pccoca.backend.productos.dto.ProductoResponse;
import gt.pccoca.backend.productos.dto.ProductoVenta;
import gt.pccoca.backend.productos.entity.Categoria;
import gt.pccoca.backend.productos.entity.Imagen;
import gt.pccoca.backend.productos.entity.Producto;
import gt.pccoca.backend.productos.repository.ImagenRepository;
import gt.pccoca.backend.productos.repository.ProductoRepository;
import gt.pccoca.backend.proveedores.repository.ProveedorRepository;
import gt.pccoca.backend.shared.Textos;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.media.MediaStorageService;
import gt.pccoca.backend.shared.media.TipoArchivo;
import gt.pccoca.backend.shared.money.Dinero;
import gt.pccoca.backend.shared.security.UsuarioActual;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Productos: Paola administra Librería y Varios; Oscar, Tecnología. Cada uno solo ve y toca lo
 * suyo: lo del otro responde 404 (no se revela qué existe). El Empleado solo recibe la vista de
 * venta, sin costo ni cantidades.
 */
@Service
public class ProductoService {

	public static final int MAX_BYTES_FOTO = 2 * 1024 * 1024;
	public static final String CODIGO_PARECIDO = "NOMBRE_PARECIDO";

	private final ProductoRepository productos;
	private final ImagenRepository imagenes;
	private final ProveedorRepository proveedores;
	private final MediaStorageService archivos;

	public ProductoService(ProductoRepository productos, ImagenRepository imagenes, ProveedorRepository proveedores,
			MediaStorageService archivos) {
		this.productos = productos;
		this.imagenes = imagenes;
		this.proveedores = proveedores;
		this.archivos = archivos;
	}

	/** Ya hay un producto con un nombre igual o parecido: se avisa con la lista (409). */
	public static class ProductoParecidoException extends BusinessException {

		private final transient List<ProductoParecido> parecidos;

		public ProductoParecidoException(List<ProductoParecido> parecidos) {
			super(HttpStatus.CONFLICT, CODIGO_PARECIDO, parecidos.getFirst().igual()
					? "Ya existe un producto con ese nombre: \"" + parecidos.getFirst().nombre() + "\" ("
							+ parecidos.getFirst().codigo() + ")"
					: "Hay productos con un nombre parecido");
			this.parecidos = List.copyOf(parecidos);
		}

		public List<ProductoParecido> getParecidos() {
			return parecidos;
		}
	}

	// ─── Lecturas ───

	@Transactional(readOnly = true)
	public List<ProductoResponse> listarAdmin(UsuarioActual yo, Categoria categoria) {
		exigirCategoria(yo, categoria);
		return ordenados(productos.findByCategoria(categoria)).stream().map(ProductoResponse::de).toList();
	}

	/** Catálogo para vender (cualquier rol con sesión): solo activos y sin datos sensibles. */
	@Transactional(readOnly = true)
	public List<ProductoVenta> catalogoVenta(Categoria categoria) {
		List<Producto> lista = categoria == null ? productos.findByActivoTrue()
				: productos.findByActivoTrueAndCategoria(categoria);
		return ordenados(lista).stream().map(ProductoVenta::de).toList();
	}

	@Transactional(readOnly = true)
	public String sugerirCodigo(UsuarioActual yo, Categoria categoria) {
		exigirCategoria(yo, categoria);
		return ReglasProducto.siguienteCodigo(productos.codigosDe(categoria), categoria);
	}

	// ─── Crear y editar ───

	@Transactional
	public ProductoResponse crear(UsuarioActual yo, ProductoRequest datos, byte[] foto, boolean confirmado) {
		ReglasProducto.validar(datos, true);
		Categoria categoria = Categoria.desde(datos.categoria());
		exigirCategoria(yo, categoria);
		validarCodigosUnicos(datos, null);
		if (!confirmado) {
			avisarParecidos(datos.nombre(), categoria, null);
		}
		Producto producto = new Producto(categoria);
		aplicarCampos(producto, datos);
		if (producto.esFraccionable()) {
			producto.setStockPaquetes(datos.stockInicial());
			// Pueden ser de varias cajas abiertas: se guarda lo que de verdad hay.
			producto.setStockSueltas(Objects.requireNonNullElse(datos.sueltasIniciales(), 0));
		} else {
			producto.setStockDisponible(datos.stockInicial());
		}
		if (foto != null) {
			producto.setImagenId(guardarFoto(foto));
		}
		return ProductoResponse.de(productos.save(producto));
	}

	/**
	 * Cambian datos, precios y semáforo, pero NO el stock (se mueve con compras, ventas y mermas)
	 * ni la categoría. {@code foto}: nueva foto; {@code quitarFoto}: quitar la actual.
	 */
	@Transactional
	public ProductoResponse editar(UsuarioActual yo, UUID id, ProductoRequest datos, byte[] foto, boolean quitarFoto,
			boolean confirmado) {
		ReglasProducto.validar(datos, false);
		Producto producto = administrado(yo, id);
		if (Categoria.desde(datos.categoria()) != producto.getCategoria()) {
			throw BusinessException.conflict("CATEGORIA_FIJA", "La categoría de un producto no se cambia");
		}
		if ((datos.fraccionable() != null) != producto.esFraccionable()) {
			throw BusinessException.conflict("TIPO_FIJO", "No se puede cambiar si es fraccionable después de crearlo");
		}
		if (producto.esFraccionable() && !datos.fraccionable().unidadesPorPaquete().equals(producto.getUnidadesPorPaquete())
				&& producto.getStockSueltas() > 0) {
			throw BusinessException.conflict("UNIDADES_POR_PAQUETE",
					"Hay unidades sueltas: las unidades por paquete solo se corrigen con todo en paquetes cerrados");
		}
		// Solo si le cambiaron el nombre: si no, se avisaría cada vez que guardan.
		if (!confirmado && !Textos.normalizar(datos.nombre()).equals(Textos.normalizar(producto.getNombre()))) {
			avisarParecidos(datos.nombre(), producto.getCategoria(), id);
		}
		validarCodigosUnicos(datos, id);
		aplicarCampos(producto, datos);
		UUID anterior = producto.getImagenId();
		if (foto != null) {
			producto.setImagenId(guardarFoto(foto));
			borrarFotoDespues(anterior);
		} else if (quitarFoto) {
			producto.setImagenId(null);
			borrarFotoDespues(anterior);
		}
		return ProductoResponse.de(producto);
	}

	/** Desactivar (deja de venderse, conserva su historia) o reactivar. Nunca se borra. */
	@Transactional
	public ProductoResponse cambiarActivo(UsuarioActual yo, UUID id, boolean activo) {
		Producto producto = administrado(yo, id);
		producto.setActivo(activo);
		return ProductoResponse.de(producto);
	}

	// ─── Para los demás servicios ───

	/** El producto, si este admin lo administra; si no existe o es del otro: 404. */
	public Producto administrado(UsuarioActual yo, UUID id) {
		return productos.findById(id)
				.filter(p -> p.getCategoria().laAdministra(yo.rol()))
				.orElseThrow(ProductoService::noExiste);
	}

	/** Igual, pero bloqueando la fila hasta el final de la transacción (para mover stock). */
	public Producto administradoConBloqueo(UsuarioActual yo, UUID id) {
		return productos.findConBloqueo(id)
				.filter(p -> p.getCategoria().laAdministra(yo.rol()))
				.orElseThrow(ProductoService::noExiste);
	}

	public static BusinessException noExiste() {
		return BusinessException.notFound("Ese producto ya no existe");
	}

	/** Lista de productos de una categoría que no es suya: 403 (como en el front). */
	public static void exigirCategoria(UsuarioActual yo, Categoria categoria) {
		if (categoria == null || !categoria.laAdministra(yo.rol())) {
			throw BusinessException.forbidden();
		}
	}

	/** La categoría de un parámetro; 400 si no es una de las tres. */
	public static Categoria categoriaValida(String valor) {
		Categoria categoria = ReglasProducto.categoria(valor);
		if (categoria == null) {
			throw gt.pccoca.backend.shared.exception.FieldValidationException.of("categoria", "Elige la categoría");
		}
		return categoria;
	}

	public static List<Producto> ordenados(List<Producto> lista) {
		Collator espanol = Collator.getInstance(Locale.forLanguageTag("es"));
		List<Producto> copia = new ArrayList<>(lista);
		copia.sort(Comparator.comparing(Producto::getNombre, espanol));
		return copia;
	}

	// ─── Detalles ───

	/** Los campos que se editan igual al crear y al editar (sin stock, tipo ni categoría). */
	private void aplicarCampos(Producto p, ProductoRequest d) {
		String codigo = d.codigo().strip().toUpperCase(Locale.ROOT);
		p.setCodigo(codigo);
		p.setCodigoBarras(Objects.requireNonNullElse(Textos.vacioANull(d.codigoBarras()), codigo));
		p.setNombre(Textos.limpiar(d.nombre()));
		p.setDescripcion(Textos.vacioANull(d.descripcion()));
		String unidad = Textos.vacioANull(d.nombreUnidad());
		// "Unidad" es lo de siempre: no se guarda.
		p.setNombreUnidad(unidad == null || unidad.equalsIgnoreCase("unidad") ? null : unidad);
		p.setSubcategoria(Textos.vacioANull(d.subcategoria()));
		p.setPrecio(Dinero.redondear(d.precio()));
		p.setMayoreo(d.mayoreo() == null ? null : d.mayoreo().desde(),
				d.mayoreo() == null ? null : Dinero.redondear(d.mayoreo().precio()));
		p.setAplicaConsumoInterno(Boolean.TRUE.equals(d.aplicaConsumoInterno()));
		ProductoRequest.Alerta alerta = ReglasProducto.alerta(d);
		p.setAlerta(alerta.bajo(), alerta.medio());
		UUID proveedorId = ReglasProducto.uuid(d.proveedorId());
		if (proveedorId != null && !proveedores.existsById(proveedorId)) {
			throw BusinessException.conflict("PROVEEDOR_NO_EXISTE", "Ese proveedor no existe");
		}
		p.setProveedorId(proveedorId);

		ProductoRequest.Fraccionable f = d.fraccionable();
		if (f == null) {
			p.setCosto(Dinero.redondear(d.costo()));
			return;
		}
		// Si la caja no se vende, no lleva precio, mayoreo ni código para escanearla.
		boolean vende = f.vende();
		p.setUnidadesPorPaquete(f.unidadesPorPaquete());
		p.setNombrePaquete(Textos.vacioANull(f.nombrePaquete()));
		p.setVendeCaja(vende);
		p.setPrecioPaquete(vende ? Dinero.redondear(f.precioPaquete()) : Dinero.CERO);
		p.setMayoreoPaquete(vende && f.mayoreoPaquete() != null ? f.mayoreoPaquete().desde() : null,
				vende && f.mayoreoPaquete() != null ? Dinero.redondear(f.mayoreoPaquete().precio()) : null);
		p.setCostoPaquete(Dinero.redondear(f.costoPaquete()));
		// Caja de 12 a Q 18 → Q 1.50 por lápiz: el costo por unidad sale del de la caja.
		p.setCosto(f.costoPaquete().divide(BigDecimal.valueOf(f.unidadesPorPaquete()), 2, RoundingMode.HALF_UP));
		p.setCodigoBarrasPaquete(vende ? Textos.vacioANull(f.codigoBarrasPaquete()) : null);
	}

	/**
	 * El código interno y los códigos de barras (unidad y caja) no se repiten en todo el catálogo:
	 * el escáner los usa para saber qué producto y qué presentación vender.
	 */
	private void validarCodigosUnicos(ProductoRequest d, UUID excluir) {
		String codigo = d.codigo().strip().toUpperCase(Locale.ROOT);
		String barras = Objects.requireNonNullElse(Textos.vacioANull(d.codigoBarras()), codigo).toUpperCase(Locale.ROOT);
		String barrasCaja = d.fraccionable() == null || !d.fraccionable().vende() ? null
				: Textos.vacioANull(d.fraccionable().codigoBarrasPaquete());
		String caja = barrasCaja == null ? null : barrasCaja.toUpperCase(Locale.ROOT);
		Set<String> buscar = new LinkedHashSet<>(List.of(codigo, barras));
		if (caja != null) {
			buscar.add(caja);
		}
		UUID sinExcluir = excluir == null ? new UUID(0, 0) : excluir;
		for (Producto p : productos.findConCodigos(buscar, sinExcluir)) {
			Set<String> ocupados = new LinkedHashSet<>(List.of(p.getCodigo().toUpperCase(Locale.ROOT),
					p.getCodigoBarras().toUpperCase(Locale.ROOT)));
			if (p.getCodigoBarrasPaquete() != null) {
				ocupados.add(p.getCodigoBarrasPaquete().toUpperCase(Locale.ROOT));
			}
			if (p.getCodigo().equalsIgnoreCase(codigo)) {
				throw BusinessException.conflict("CODIGO_REPETIDO",
						"El código " + codigo + " ya es de \"" + p.getNombre() + "\"");
			}
			if (ocupados.contains(barras)) {
				throw BusinessException.conflict("CODIGO_REPETIDO", "Ese código de barras ya es de \"" + p.getNombre() + "\"");
			}
			if (caja != null && ocupados.contains(caja)) {
				throw BusinessException.conflict("CODIGO_REPETIDO", "El código de la caja ya es de \"" + p.getNombre() + "\"");
			}
		}
	}

	private void avisarParecidos(String nombre, Categoria categoria, UUID excluir) {
		List<ProductoParecido> parecidos = ReglasProducto.parecidos(productos.findByCategoria(categoria), nombre,
				categoria, excluir);
		if (!parecidos.isEmpty()) {
			throw new ProductoParecidoException(parecidos);
		}
	}

	/** Guarda la foto revisando que de verdad sea JPG, PNG o WebP (por su contenido). */
	private UUID guardarFoto(byte[] foto) {
		if (foto.length > MAX_BYTES_FOTO) {
			throw new BusinessException(HttpStatus.CONTENT_TOO_LARGE, "ARCHIVO_MUY_GRANDE", "La foto pesa más de 2 MB");
		}
		String tipo = TipoArchivo.detectar(foto);
		if (!TipoArchivo.esImagen(tipo)) {
			throw BusinessException.badRequest("TIPO_ARCHIVO", "La foto debe ser JPG, PNG o WebP");
		}
		Imagen imagen = imagenes.save(new Imagen(tipo, foto.length));
		archivos.guardar(Imagen.CARPETA, imagen.getId(), foto);
		return imagen.getId();
	}

	/** La foto anterior se borra cuando el cambio ya quedó guardado (si falla, se conserva). */
	private void borrarFotoDespues(UUID imagenId) {
		if (imagenId == null) {
			return;
		}
		imagenes.deleteById(imagenId);
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				archivos.borrar(Imagen.CARPETA, imagenId);
			}
		});
	}
}
