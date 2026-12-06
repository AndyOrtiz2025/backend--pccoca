package gt.pccoca.backend.devoluciones.service;

import gt.pccoca.backend.compras.entity.Reclamo;
import gt.pccoca.backend.compras.repository.ReclamoRepository;
import gt.pccoca.backend.devoluciones.dto.DevolucionRequest;
import gt.pccoca.backend.devoluciones.dto.DevolucionResponse;
import gt.pccoca.backend.devoluciones.dto.ResultadoDevolucion;
import gt.pccoca.backend.devoluciones.dto.VentaParaDevolucion;
import gt.pccoca.backend.devoluciones.entity.Devolucion;
import gt.pccoca.backend.devoluciones.entity.EstadoDevuelto;
import gt.pccoca.backend.devoluciones.entity.LineaDevolucion;
import gt.pccoca.backend.devoluciones.repository.DevolucionRepository;
import gt.pccoca.backend.inventario.entity.TipoMovimiento;
import gt.pccoca.backend.inventario.service.StockService;
import gt.pccoca.backend.productos.dto.ProductoVenta;
import gt.pccoca.backend.productos.entity.Categoria;
import gt.pccoca.backend.productos.entity.Presentacion;
import gt.pccoca.backend.productos.entity.Producto;
import gt.pccoca.backend.productos.repository.ProductoRepository;
import gt.pccoca.backend.shared.counters.ContadorDocumentoService;
import gt.pccoca.backend.shared.counters.TipoDocumento;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.idempotency.IdempotenciaService;
import gt.pccoca.backend.shared.money.Dinero;
import gt.pccoca.backend.shared.security.Rol;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import gt.pccoca.backend.ventas.entity.Comprobante;
import gt.pccoca.backend.ventas.entity.LineaComprobante;
import gt.pccoca.backend.ventas.repository.ComprobanteRepository;
import gt.pccoca.backend.ventas.service.ReglasVenta;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Devoluciones de clientes (sección 8.8), todo o nada:
 * <ul>
 * <li>Hasta 3 días desde la compra; después, o si la boleta ya se usó, con la autorización de
 * Paola u Oscar.</li>
 * <li>Con comprobante vale lo que pagó (con vale, su parte proporcional); sin comprobante, el
 * precio actual.</li>
 * <li>Buen estado vuelve al stock; defectuoso no, y queda como reclamo al proveedor.</li>
 * <li>Nunca se devuelve dinero: el saldo se usa completo en lo que se lleva; si se pasa, paga la
 * diferencia.</li>
 * </ul>
 * Orden de bloqueo: la boleta, después los productos (por id) y al final el contador.
 */
@Service
public class DevolucionService {

	public static final int PLAZO_DIAS = 3;
	public static final int MAX_LINEAS = 50;
	public static final int MAX_CANTIDAD = 10_000;
	static final String DATOS = "DATOS_INVALIDOS";
	private static final Pattern NUMERO = Pattern.compile("^\\d{1,9}$");
	private static final Pattern PREFIJO_NO = Pattern.compile("^no\\.?\\s*", Pattern.CASE_INSENSITIVE);

	private final DevolucionRepository devoluciones;
	private final ComprobanteRepository comprobantes;
	private final ProductoRepository productos;
	private final ReclamoRepository reclamos;
	private final StockService stock;
	private final ContadorDocumentoService contadores;
	private final IdempotenciaService idempotencia;
	private final HoraGuatemala hora;

	public DevolucionService(DevolucionRepository devoluciones, ComprobanteRepository comprobantes,
			ProductoRepository productos, ReclamoRepository reclamos, StockService stock,
			ContadorDocumentoService contadores, IdempotenciaService idempotencia, HoraGuatemala hora) {
		this.devoluciones = devoluciones;
		this.comprobantes = comprobantes;
		this.productos = productos;
		this.reclamos = reclamos;
		this.stock = stock;
		this.contadores = contadores;
		this.idempotencia = idempotencia;
		this.hora = hora;
	}

	/**
	 * Lo vendido de un producto en una presentación dentro de la boleta (si la venta tuvo dos
	 * líneas del mismo producto, se suman).
	 *
	 * @param proporcional hubo vale o precios distintos: lo devuelto vale su parte de lo cobrado
	 */
	private record Vendido(LineaComprobante primera, int cantidad, BigDecimal cobrado, boolean proporcional) {

		/** Lo que pagó por cada uno. */
		BigDecimal precioPagado() {
			return proporcional
					? cobrado.divide(BigDecimal.valueOf(cantidad), Dinero.DECIMALES, RoundingMode.HALF_UP)
					: primera.getPrecioUnitario();
		}

		/**
		 * Lo que valen {@code n} más cuando ya se devolvieron {@code antes}: entre todas las
		 * devoluciones suman exactamente lo cobrado, ni un centavo de más.
		 */
		BigDecimal valor(int antes, int n) {
			if (!proporcional) {
				return Dinero.multiplicar(primera.getPrecioUnitario(), n);
			}
			return hasta(antes + n).subtract(hasta(antes));
		}

		private BigDecimal hasta(int k) {
			return cobrado.multiply(BigDecimal.valueOf(k)).divide(BigDecimal.valueOf(cantidad), Dinero.DECIMALES,
					RoundingMode.HALF_UP);
		}
	}

	/** Lo que se va a guardar de cada línea devuelta. */
	private record Devuelta(Producto producto, Presentacion presentacion, int cantidad, EstadoDevuelto estado,
			String nota, BigDecimal precio, BigDecimal subtotal) {
	}

	private record Llevada(Producto producto, Presentacion presentacion, int cantidad, BigDecimal precio,
			BigDecimal subtotal) {
	}

	// ─── Buscar la venta ───

	/** Por el número del comprobante: "000245", "245" o "No. 000245". Cualquier empleado. */
	@Transactional(readOnly = true)
	public VentaParaDevolucion buscarVenta(String texto) {
		Comprobante c = leerNumero(texto).flatMap(comprobantes::findByNumero)
				.orElseThrow(() -> BusinessException.notFound("No hay ninguna venta con ese número. Revisa el comprobante."));
		List<Devolucion> anteriores = devoluciones.findByComprobanteIdOrderByFechaAsc(c.getId());
		Map<String, Vendido> vendidos = vendidos(c);
		List<VentaParaDevolucion.Linea> lineas = vendidos.entrySet().stream().map(e -> {
			Vendido v = e.getValue();
			LineaComprobante l = v.primera();
			int devueltas = yaDevueltas(anteriores, l.getProductoId(), l.getPresentacion());
			return new VentaParaDevolucion.Linea(l.getProductoId(), l.getCodigo(), l.getNombre(), l.getPresentacion(),
					l.getNombrePaquete(), v.precioPagado(), v.cantidad(), devueltas, Math.max(0, v.cantidad() - devueltas));
		}).toList();
		return new VentaParaDevolucion(c.getId(), c.getNumero(), c.getFecha(), c.getAtendio(),
				dias(HoraGuatemala.diaDe(c.getFecha()), hora.hoy()), anteriores.stream().map(DevolucionService::anterior).toList(),
				lineas);
	}

	// ─── Registrar ───

	@Transactional
	public ResultadoDevolucion registrar(UsuarioActual yo, DevolucionRequest datos, String clave) {
		revisar(datos);
		return idempotencia.ejecutar(yo.id(), "devolucion", clave, datos, ResultadoDevolucion.class,
				() -> devolver(yo, datos));
	}

	private ResultadoDevolucion devolver(UsuarioActual yo, DevolucionRequest datos) {
		LocalDate hoy = hora.hoy();
		Comprobante comprobante = null;
		if (datos.comprobanteId() != null) {
			comprobante = uuid(datos.comprobanteId()).flatMap(comprobantes::findConBloqueo)
					.orElseThrow(() -> BusinessException.conflict("VENTA_NO_EXISTE", "Esa venta no existe"));
		}
		LocalDate fechaCompra = comprobante != null ? HoraGuatemala.diaDe(comprobante.getFecha())
				: LocalDate.parse(datos.fechaCompra());
		if (fechaCompra.isAfter(hoy)) {
			throw invalido("La fecha de compra no puede ser futura");
		}
		int dias = dias(fechaCompra, hoy);
		boolean fueraDePlazo = dias > PLAZO_DIAS;
		if (fueraDePlazo && datos.autorizo() == null) {
			throw conflicto("Pasaron " + dias + " días desde la compra: necesita la autorización de Paola u Oscar");
		}
		List<Devolucion> anteriores = comprobante == null ? List.of()
				: devoluciones.findByComprobanteIdOrderByFechaAsc(comprobante.getId());

		// Productos bloqueados en orden por id, como en las ventas.
		Set<UUID> ids = new LinkedHashSet<>();
		datos.devuelto().forEach(d -> ids.add(UUID.fromString(d.productoId())));
		datos.llevo().forEach(l -> ids.add(UUID.fromString(l.productoId())));
		Map<UUID, Producto> porId = productos.findConBloqueoOrdenados(new ArrayList<>(ids)).stream()
				.collect(Collectors.toMap(Producto::getId, Function.identity()));

		// 1. Lo que devuelve: cuánto vale.
		List<Devuelta> devueltas = revisarDevuelto(datos.devuelto(), porId, comprobante, anteriores);
		BigDecimal saldo = Dinero.redondear(devueltas.stream().map(Devuelta::subtotal).reduce(BigDecimal.ZERO,
				BigDecimal::add));
		if (!anteriores.isEmpty() && datos.autorizo() == null) {
			throw conflicto("Esta boleta ya se usó en la devolución "
					+ anteriores.stream().map(Devolucion::getNumero).collect(Collectors.joining(", "))
					+ ": necesita la autorización de Paola u Oscar");
		}

		// 2. Lo que se lleva: como una venta (precio de hoy con mayoreo, producto activo).
		List<Llevada> llevadas = revisarLlevo(datos.llevo(), porId);
		BigDecimal totalLlevo = Dinero.redondear(llevadas.stream().map(Llevada::subtotal).reduce(BigDecimal.ZERO,
				BigDecimal::add));
		BigDecimal diferencia = totalLlevo.subtract(saldo);
		if (diferencia.signum() < 0) {
			throw conflicto("Falta escoger " + quetzales(diferencia.negate())
					+ ": el saldo a favor se usa completo, no se devuelve dinero");
		}

		// 3. Todo revisado: número, stock y reclamos.
		Devolucion d = new Devolucion(contadores.siguienteNumero(TipoDocumento.DEVOLUCION), hora.ahora(), yo.id(),
				yo.usuario(), yo.nombre());
		if (comprobante != null) {
			d.deLaBoleta(comprobante.getId(), comprobante.getNumero(), anteriores.size() + 1);
		}
		boolean guardarAutorizo = datos.autorizo() != null && (fueraDePlazo || !anteriores.isEmpty());
		d.cerrar(fechaCompra, dias, guardarAutorizo ? datos.autorizo().por() : null,
				guardarAutorizo ? datos.autorizo().motivo().strip() : null, saldo, totalLlevo, diferencia);
		String detalle = "Devolución " + d.getNumero();

		// Primero entra lo devuelto (así el mismo producto en buen estado se puede llevar otra vez).
		for (Devuelta x : devueltas) {
			Producto p = x.producto();
			d.agregar(new LineaDevolucion(LineaDevolucion.DEVUELTO, p.getId(), p.getCodigo(), p.getNombre(),
					x.presentacion(), x.presentacion() == Presentacion.PAQUETE ? p.nombreDelPaquete() : null, null,
					x.cantidad(), x.precio(), x.subtotal(), x.estado(), x.nota()));
			if (x.estado() == EstadoDevuelto.BUEN_ESTADO) {
				stock.meter(p, x.presentacion(), x.cantidad(), TipoMovimiento.DEVOLUCION, detalle, costoActual(p,
						x.presentacion()), yo);
			}
		}
		for (Llevada x : llevadas) {
			Producto p = x.producto();
			BigDecimal costo;
			try {
				costo = stock.sacar(p, x.presentacion(), x.cantidad(), TipoMovimiento.CAMBIO, detalle, yo);
			} catch (BusinessException e) {
				throw new BusinessException(e.getStatus(), e.getCode(), p.getNombre() + ": " + e.getMessage());
			}
			LineaDevolucion linea = new LineaDevolucion(LineaDevolucion.LLEVO, p.getId(), p.getCodigo(), p.getNombre(),
					x.presentacion(), ReglasVenta.nombrePaquete(p, x.presentacion()),
					ReglasVenta.nombreUnidad(p, x.presentacion()), x.cantidad(), x.precio(), x.subtotal(), null, null);
			linea.setCostoUnitario(costo);
			d.agregar(linea);
		}
		devoluciones.save(d);

		// Defectuoso: se le reclama al proveedor. Sin proveedor no hay a quién: cuenta como pérdida.
		for (Devuelta x : devueltas) {
			Producto p = x.producto();
			if (x.estado() == EstadoDevuelto.DEFECTUOSO && p.getProveedorId() != null) {
				reclamos.save(Reclamo.deDevolucion(p.getProveedorId(), p.getCategoria().dueno().valor(), d.getId(),
						p.getId(), x.presentacion(), x.cantidad(), costoActual(p, x.presentacion()),
						x.nota() == null ? "Defectuoso (devolución de cliente)" : x.nota(), d.getFecha()));
			}
		}

		Set<Producto> afectados = new LinkedHashSet<>();
		devueltas.stream().filter(x -> x.estado() == EstadoDevuelto.BUEN_ESTADO).forEach(x -> afectados.add(x.producto()));
		llevadas.forEach(x -> afectados.add(x.producto()));
		return new ResultadoDevolucion(DevolucionResponse.de(d), afectados.stream().map(ProductoVenta::de).toList());
	}

	private static List<Devuelta> revisarDevuelto(List<DevolucionRequest.Devuelto> lista, Map<UUID, Producto> porId,
			Comprobante comprobante, List<Devolucion> anteriores) {
		Map<String, Vendido> vendidos = comprobante == null ? Map.of() : vendidos(comprobante);
		Set<String> claves = new HashSet<>();
		Map<String, Integer> pedidasDeLinea = new HashMap<>();
		List<Devuelta> devueltas = new ArrayList<>();
		for (DevolucionRequest.Devuelto x : lista) {
			Producto p = porId.get(UUID.fromString(x.productoId()));
			if (p == null) {
				throw conflicto("Uno de los productos devueltos ya no existe");
			}
			Presentacion presentacion = Presentacion.desde(x.presentacion());
			EstadoDevuelto estado = EstadoDevuelto.desde(x.estado());
			if (!claves.add(p.getId() + "|" + presentacion.valor() + "|" + estado.valor())) {
				throw invalido(p.getNombre() + " está repetido: suma las cantidades");
			}
			BigDecimal precio;
			BigDecimal subtotal;
			if (comprobante != null) {
				String k = p.getId() + "|" + presentacion.valor();
				Vendido v = vendidos.get(k);
				if (v == null) {
					throw conflicto(p.getNombre() + " no está en esa venta");
				}
				int pedidas = pedidasDeLinea.merge(k, x.cantidad(), Integer::sum);
				int disponibles = v.cantidad() - yaDevueltas(anteriores, p.getId(), presentacion);
				if (pedidas > disponibles) {
					throw conflicto(disponibles > 0 ? "De " + p.getNombre() + " solo se pueden devolver " + disponibles
							: p.getNombre() + " ya se devolvió completo");
				}
				// Con vale se reconoce lo que pagó de verdad, no el precio de lista.
				precio = v.precioPagado();
				int antes = v.cantidad() - disponibles + (pedidas - x.cantidad());
				subtotal = v.valor(antes, x.cantidad());
			} else {
				if (presentacion == Presentacion.PAQUETE && !p.esFraccionable()) {
					throw invalido(p.getNombre() + " no se vende por caja");
				}
				precio = presentacion == Presentacion.PAQUETE
						? (p.getPrecioPaquete() == null ? Dinero.CERO : p.getPrecioPaquete())
						: p.getPrecio();
				subtotal = Dinero.multiplicar(precio, x.cantidad());
			}
			String nota = x.nota() == null || x.nota().isBlank() ? null : x.nota().strip();
			devueltas.add(new Devuelta(p, presentacion, x.cantidad(), estado, nota, precio, subtotal));
		}
		return devueltas;
	}

	private static List<Llevada> revisarLlevo(List<DevolucionRequest.Llevo> lista, Map<UUID, Producto> porId) {
		Set<String> vistas = new HashSet<>();
		List<Llevada> llevadas = new ArrayList<>();
		for (DevolucionRequest.Llevo x : lista) {
			if (!vistas.add(x.productoId() + "|" + x.presentacion())) {
				throw invalido("Un producto que se lleva está repetido: suma las cantidades");
			}
			Producto p = porId.get(UUID.fromString(x.productoId()));
			if (p == null || !p.isActivo()) {
				throw conflicto("Uno de los productos que se lleva ya no existe");
			}
			Presentacion presentacion = Presentacion.desde(x.presentacion());
			if (presentacion == Presentacion.PAQUETE && !ReglasVenta.permitePaquete(p)) {
				throw invalido(p.getNombre() + ": Este producto no se vende por paquete");
			}
			BigDecimal precio = ReglasVenta.calcularPrecio(p, presentacion, x.cantidad()).unitario();
			llevadas.add(new Llevada(p, presentacion, x.cantidad(), precio, Dinero.multiplicar(precio, x.cantidad())));
		}
		return llevadas;
	}

	// ─── Lista ───

	/**
	 * Las más recientes primero. El empleado ve todas (para buscarlas y reimprimirlas); Paola y
	 * Oscar, las que tocan productos de sus categorías.
	 */
	@Transactional(readOnly = true)
	public List<DevolucionResponse> listar(UsuarioActual yo) {
		List<Devolucion> todas = devoluciones.findAllByOrderByFechaDesc();
		if (yo.rol() == Rol.EMPLEADO) {
			return todas.stream().map(DevolucionResponse::de).toList();
		}
		Set<UUID> ids = todas.stream().flatMap(d -> d.getLineas().stream()).map(LineaDevolucion::getProductoId)
				.collect(Collectors.toSet());
		Map<UUID, Categoria> categoria = productos.findAllById(ids).stream()
				.collect(Collectors.toMap(Producto::getId, Producto::getCategoria));
		return todas.stream()
				.filter(d -> d.getLineas().stream().anyMatch(l -> {
					Categoria c = categoria.get(l.getProductoId());
					return c != null && c.laAdministra(yo.rol());
				}))
				.map(DevolucionResponse::de)
				.toList();
	}

	// ─── Ayudas ───

	private static Map<String, Vendido> vendidos(Comprobante c) {
		Map<String, List<LineaComprobante>> grupos = new LinkedHashMap<>();
		for (LineaComprobante l : c.getLineas()) {
			grupos.computeIfAbsent(l.getProductoId() + "|" + l.getPresentacion().valor(), k -> new ArrayList<>()).add(l);
		}
		Map<String, Vendido> vendidos = new LinkedHashMap<>();
		grupos.forEach((k, ls) -> {
			int cantidad = ls.stream().mapToInt(LineaComprobante::getCantidad).sum();
			BigDecimal cobrado = ls.stream()
					.map(l -> l.getDescuento() == null ? l.getSubtotal() : l.getSubtotal().subtract(l.getDescuento()))
					.reduce(BigDecimal.ZERO, BigDecimal::add);
			boolean proporcional = ls.stream().anyMatch(l -> l.getDescuento() != null)
					|| ls.stream().map(l -> l.getPrecioUnitario().stripTrailingZeros()).distinct().count() > 1;
			vendidos.put(k, new Vendido(ls.getFirst(), cantidad, Dinero.redondear(cobrado), proporcional));
		});
		return vendidos;
	}

	private static int yaDevueltas(List<Devolucion> anteriores, UUID productoId, Presentacion presentacion) {
		return anteriores.stream().flatMap(d -> d.devuelto().stream())
				.filter(l -> l.getProductoId().equals(productoId) && l.getPresentacion() == presentacion)
				.mapToInt(LineaDevolucion::getCantidad).sum();
	}

	private static VentaParaDevolucion.Anterior anterior(Devolucion d) {
		return new VentaParaDevolucion.Anterior(d.getNumero(), d.getFecha(), d.getAtendio(),
				d.getAutorizoPor() == null ? null
						: new DevolucionResponse.Autorizo(d.getAutorizoPor(), d.getAutorizoMotivo()),
				d.devuelto().stream().map(l -> new VentaParaDevolucion.Devuelto(nombre(l), l.getCantidad(), l.getEstado()))
						.toList(),
				d.llevo().stream().map(l -> new VentaParaDevolucion.Llevo(nombre(l), l.getCantidad())).toList());
	}

	/** "Lápiz (caja)" si fue por paquete. */
	private static String nombre(LineaDevolucion l) {
		return l.getPresentacion() == Presentacion.PAQUETE
				? l.getNombre() + " (" + (l.getNombrePaquete() == null ? "paquete" : l.getNombrePaquete())
						.toLowerCase(Locale.ROOT) + ")"
				: l.getNombre();
	}

	private static BigDecimal costoActual(Producto p, Presentacion presentacion) {
		BigDecimal costo = presentacion == Presentacion.PAQUETE ? p.getCostoPaquete() : p.getCosto();
		return costo == null ? Dinero.CERO : costo;
	}

	static Optional<String> leerNumero(String texto) {
		if (texto == null) {
			return Optional.empty();
		}
		String limpio = PREFIJO_NO.matcher(texto.strip()).replaceFirst("").strip();
		if (!NUMERO.matcher(limpio).matches()) {
			return Optional.empty();
		}
		long n = Long.parseLong(limpio);
		return n > 0 ? Optional.of(TipoDocumento.COMPROBANTE.formatear(n)) : Optional.empty();
	}

	private static int dias(LocalDate desde, LocalDate hasta) {
		return (int) ChronoUnit.DAYS.between(desde, hasta);
	}

	private static Optional<UUID> uuid(String texto) {
		try {
			return Optional.of(UUID.fromString(texto));
		} catch (IllegalArgumentException e) {
			return Optional.empty();
		}
	}

	/** "Q 1,234.50", como formatQ del front. */
	static String quetzales(BigDecimal monto) {
		return "Q " + new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US)).format(monto);
	}

	private static BusinessException invalido(String mensaje) {
		return BusinessException.badRequest(DATOS, mensaje);
	}

	private static BusinessException conflicto(String mensaje) {
		return BusinessException.conflict("DEVOLUCION_NO_VALIDA", mensaje);
	}

	// ─── La forma de lo que llegó (lo mismo que valida el front) ───

	private static void revisar(DevolucionRequest d) {
		if (d == null || d.devuelto() == null || d.devuelto().isEmpty()) {
			throw invalido("Elige lo que devuelve");
		}
		if (d.llevo() == null || d.llevo().isEmpty()) {
			throw invalido("Agrega lo que se lleva: el saldo no se devuelve en dinero");
		}
		if (d.devuelto().size() > MAX_LINEAS || d.llevo().size() > MAX_LINEAS) {
			throw invalido("Máximo 50 productos");
		}
		if (d.comprobanteId() == null) {
			if (d.fechaCompra() == null) {
				throw invalido("Escribe cuándo lo compró");
			}
			try {
				LocalDate.parse(d.fechaCompra());
			} catch (DateTimeParseException e) {
				throw invalido("Fecha no válida");
			}
		}
		Stream.concat(d.devuelto().stream().map(x -> x == null ? null : new String[] { x.productoId(), x.presentacion() }),
				d.llevo().stream().map(x -> x == null ? null : new String[] { x.productoId(), x.presentacion() }))
				.forEach(par -> {
					if (par == null || uuid(par[0] == null ? "" : par[0]).isEmpty()) {
						throw conflicto("Uno de los productos ya no existe");
					}
					if (!"unidad".equals(par[1]) && !"paquete".equals(par[1])) {
						throw invalido("Elige si es por unidad o por paquete");
					}
				});
		for (DevolucionRequest.Devuelto x : d.devuelto()) {
			cantidad(x.cantidad());
			if (EstadoDevuelto.buscar(x.estado()).isEmpty()) {
				throw invalido("Marca cómo viene");
			}
			if (x.nota() != null && x.nota().strip().length() > 120) {
				throw invalido("Máximo 120 caracteres");
			}
		}
		d.llevo().forEach(x -> cantidad(x.cantidad()));
		if (d.autorizo() != null) {
			if (!"Paola".equals(d.autorizo().por()) && !"Oscar".equals(d.autorizo().por())) {
				throw invalido("Elige quién autorizó");
			}
			String motivo = d.autorizo().motivo() == null ? "" : d.autorizo().motivo().strip();
			if (motivo.length() < 3) {
				throw invalido("Escribe por qué se autorizó");
			}
			if (motivo.length() > 150) {
				throw invalido("Máximo 150 caracteres");
			}
		}
	}

	private static void cantidad(Integer n) {
		if (n == null) {
			throw invalido("Escribe la cantidad");
		}
		if (n <= 0) {
			throw invalido("La cantidad debe ser mayor a 0");
		}
		if (n > MAX_CANTIDAD) {
			throw invalido("Revisa la cantidad: máximo 10,000");
		}
	}
}
