package gt.pccoca.backend.ventas.service;

import gt.pccoca.backend.inventario.service.StockService;
import gt.pccoca.backend.productos.dto.ProductoVenta;
import gt.pccoca.backend.productos.entity.Presentacion;
import gt.pccoca.backend.productos.entity.Producto;
import gt.pccoca.backend.productos.repository.ProductoRepository;
import gt.pccoca.backend.shared.counters.ContadorDocumentoService;
import gt.pccoca.backend.shared.counters.TipoDocumento;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.idempotency.IdempotenciaService;
import gt.pccoca.backend.shared.money.Dinero;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.ventas.dto.ComprobanteResponse;
import gt.pccoca.backend.ventas.dto.LineaCarrito;
import gt.pccoca.backend.ventas.dto.ResultadoVenta;
import gt.pccoca.backend.ventas.dto.RevisarValeRequest;
import gt.pccoca.backend.ventas.dto.ValeRequest;
import gt.pccoca.backend.ventas.dto.ValeRevisado;
import gt.pccoca.backend.ventas.dto.VentaRequest;
import gt.pccoca.backend.ventas.entity.Comprobante;
import gt.pccoca.backend.ventas.entity.LineaComprobante;
import gt.pccoca.backend.ventas.repository.ComprobanteRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Confirmar el carrito del empleado (sección 8.7). Todo o nada: si una línea falla no se
 * descuenta nada. Los precios se calculan aquí con los datos del servidor; el navegador solo
 * manda qué y cuánto.
 *
 * <p>Para que dos ventas al mismo tiempo no vendan la misma última unidad, los productos se
 * bloquean ({@code FOR UPDATE}) siempre en el mismo orden (por id): así no se traban entre ellas.
 * El número de comprobante sale del contador en la misma transacción, por eso no quedan huecos.
 */
@Service
public class VentaService {

	public static final int MAX_LINEAS = 100;
	public static final int MAX_CANTIDAD = 10_000;
	public static final BigDecimal MAX_VALE = BigDecimal.valueOf(100_000);
	static final String DATOS = "DATOS_INVALIDOS";
	static final String NO_EXISTE = "Un producto del carrito ya no existe";

	private final ProductoRepository productos;
	private final ComprobanteRepository comprobantes;
	private final StockService stock;
	private final ContadorDocumentoService contadores;
	private final IdempotenciaService idempotencia;
	private final Clock clock;

	public VentaService(ProductoRepository productos, ComprobanteRepository comprobantes, StockService stock,
			ContadorDocumentoService contadores, IdempotenciaService idempotencia, Clock clock) {
		this.productos = productos;
		this.comprobantes = comprobantes;
		this.stock = stock;
		this.contadores = contadores;
		this.idempotencia = idempotencia;
		this.clock = clock;
	}

	/** Una línea ya revisada, con su producto y lo que se cobra. */
	private record Linea(Producto producto, TipoLinea tipo, Presentacion presentacion, int cantidad, String motivo,
			ReglasVenta.Precio precio, BigDecimal subtotal) {
	}

	@Transactional
	public ResultadoVenta registrar(UsuarioActual yo, VentaRequest datos, String clave) {
		List<LineaCarrito> lineas = datos == null ? null : datos.lineas();
		revisarLineas(lineas);
		revisarDatosVale(datos.vale());
		return idempotencia.ejecutar(yo.id(), "venta", clave, datos, ResultadoVenta.class,
				() -> vender(yo, lineas, datos.vale()));
	}

	/**
	 * "¿Se puede dar este vale?" antes de confirmar. Solo responde sí o no y el nuevo total: el
	 * empleado nunca ve el costo ni la ganancia.
	 */
	@Transactional(readOnly = true)
	public ValeRevisado revisarVale(RevisarValeRequest datos) {
		List<LineaCarrito> lineas = datos == null ? null : datos.lineas();
		revisarLineas(lineas);
		revisarMonto(datos.monto());
		Map<UUID, Producto> porId = porId(productos.findAllById(ids(lineas)));
		List<Linea> revisadas = revisar(lineas, porId);
		BigDecimal subtotal = subtotal(revisadas);
		String error = ReglasVenta.validarVale(subtotal, costo(revisadas), datos.monto());
		if (error != null) {
			throw BusinessException.conflict("VALE_NO_VALIDO", error);
		}
		BigDecimal monto = Dinero.redondear(datos.monto());
		return new ValeRevisado(subtotal, monto, subtotal.subtract(monto));
	}

	private ResultadoVenta vender(UsuarioActual yo, List<LineaCarrito> lineasCarrito, ValeRequest vale) {
		// Se bloquean en orden por id: dos ventas con los mismos productos nunca se traban.
		Map<UUID, Producto> porId = porId(productos.findConBloqueoOrdenados(new ArrayList<>(ids(lineasCarrito))));
		List<Linea> lineas = revisar(lineasCarrito, porId);
		// Los precios y el costo se toman ANTES de sacar el stock: al acabarse los lotes viejos
		// puede entrar el precio programado, y esta venta se cobra con el de ahora.
		BigDecimal subtotal = subtotal(lineas);
		BigDecimal costo = costo(lineas);
		List<Linea> ventas = lineas.stream().filter(l -> l.tipo() == TipoLinea.VENTA).toList();

		Instant ahora = Instant.now(clock);
		Comprobante comprobante = ventas.isEmpty() ? null
				: new Comprobante(contadores.siguienteNumero(TipoDocumento.COMPROBANTE), ahora, yo.id(), yo.usuario(),
						yo.nombre());
		for (Linea l : lineas) {
			String detalle = l.tipo() == TipoLinea.VENTA ? "Comprobante " + comprobante.getNumero() : l.motivo();
			BigDecimal costoSalida;
			try {
				costoSalida = stock.sacar(l.producto(), l.presentacion(), l.cantidad(), l.tipo().movimiento(), detalle,
						yo);
			} catch (BusinessException e) {
				throw new BusinessException(e.getStatus(), e.getCode(), l.producto().getNombre() + ": " + e.getMessage());
			}
			if (l.tipo() == TipoLinea.VENTA) {
				Producto p = l.producto();
				comprobante.agregar(new LineaComprobante(p.getId(), p.getCodigo(), p.getNombre(), l.presentacion(),
						ReglasVenta.nombrePaquete(p, l.presentacion()), ReglasVenta.nombreUnidad(p, l.presentacion()),
						l.cantidad(), l.precio().unitario(), l.subtotal(), costoSalida));
			}
		}

		if (vale != null) {
			String error = ReglasVenta.validarVale(subtotal, costo, vale.monto());
			if (error != null) {
				throw BusinessException.conflict("VALE_NO_VALIDO", error);
			}
		}
		if (comprobante != null) {
			cerrar(comprobante, subtotal, vale);
			comprobantes.save(comprobante);
		}

		Set<Producto> afectados = new LinkedHashSet<>();
		lineas.forEach(l -> afectados.add(l.producto()));
		return new ResultadoVenta(comprobante == null ? null : ComprobanteResponse.de(comprobante),
				(int) lineas.stream().filter(l -> l.tipo() == TipoLinea.CONSUMO_INTERNO).count(),
				(int) lineas.stream().filter(l -> l.tipo() == TipoLinea.MERMA).count(),
				afectados.stream().map(ProductoVenta::de).toList());
	}

	/** Total y, si hay vale, su reparto por línea (lo que sobra del redondeo, a la más grande). */
	private static void cerrar(Comprobante c, BigDecimal subtotal, ValeRequest vale) {
		if (vale == null) {
			c.cerrar(subtotal, null, null, null, null);
			return;
		}
		BigDecimal monto = Dinero.redondear(vale.monto());
		List<BigDecimal> partes = ReglasVenta.repartirVale(
				c.getLineas().stream().map(LineaComprobante::getSubtotal).toList(), monto);
		for (int i = 0; i < partes.size(); i++) {
			if (partes.get(i).signum() > 0) {
				c.getLineas().get(i).setDescuento(partes.get(i));
			}
		}
		c.cerrar(subtotal.subtract(monto), subtotal, monto, vale.autorizo(), vale.motivo().trim());
	}

	/** Cada línea contra su producto: que exista, esté activo y se pueda vender así. */
	private static List<Linea> revisar(List<LineaCarrito> lineas, Map<UUID, Producto> porId) {
		List<Linea> revisadas = new ArrayList<>();
		for (LineaCarrito l : lineas) {
			Producto p = porId.get(UUID.fromString(l.productoId()));
			if (p == null || !p.isActivo()) {
				throw BusinessException.conflict("PRODUCTO_NO_DISPONIBLE", NO_EXISTE);
			}
			TipoLinea tipo = TipoLinea.desde(l.tipo()).orElseThrow();
			Presentacion presentacion = Presentacion.desde(l.presentacion());
			String motivo = l.motivo() == null || l.motivo().isBlank() ? null : l.motivo().trim();
			String error = ReglasVenta.validarLinea(p, tipo, presentacion, motivo);
			if (error != null) {
				throw BusinessException.badRequest("LINEA_NO_VALIDA", p.getNombre() + ": " + error);
			}
			ReglasVenta.Precio precio = ReglasVenta.calcularPrecio(p, presentacion, l.cantidad());
			BigDecimal subtotal = tipo == TipoLinea.VENTA ? Dinero.multiplicar(precio.unitario(), l.cantidad())
					: Dinero.CERO;
			revisadas.add(new Linea(p, tipo, presentacion, l.cantidad(), motivo, precio, subtotal));
		}
		return revisadas;
	}

	private static BigDecimal subtotal(List<Linea> lineas) {
		return Dinero.redondear(lineas.stream().map(Linea::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add));
	}

	/** Lo que costó lo que se cobra (último costo de compra), para el tope del vale. */
	private static BigDecimal costo(List<Linea> lineas) {
		return Dinero.redondear(lineas.stream()
				.filter(l -> l.tipo() == TipoLinea.VENTA)
				.map(l -> ReglasVenta.costoActual(l.producto(), l.presentacion())
						.multiply(BigDecimal.valueOf(l.cantidad())))
				.reduce(BigDecimal.ZERO, BigDecimal::add));
	}

	private static Set<UUID> ids(List<LineaCarrito> lineas) {
		return lineas.stream().map(l -> UUID.fromString(l.productoId()))
				.collect(Collectors.toCollection(LinkedHashSet::new));
	}

	private static Map<UUID, Producto> porId(List<Producto> lista) {
		return lista.stream().collect(Collectors.toMap(Producto::getId, Function.identity()));
	}

	/** La forma de lo que llegó (lo mismo que valida el front con Zod). */
	private static void revisarLineas(List<LineaCarrito> lineas) {
		if (lineas == null || lineas.isEmpty()) {
			throw invalido("El carrito está vacío");
		}
		if (lineas.size() > MAX_LINEAS) {
			throw invalido("El carrito tiene demasiadas líneas (máximo 100)");
		}
		for (LineaCarrito l : lineas) {
			if (l == null || !esUuid(l.productoId())) {
				throw BusinessException.conflict("PRODUCTO_NO_DISPONIBLE", NO_EXISTE);
			}
			if (TipoLinea.desde(l.tipo()).isEmpty()) {
				throw invalido("Elige si es venta, consumo interno o merma");
			}
			if (!"unidad".equals(l.presentacion()) && !"paquete".equals(l.presentacion())) {
				throw invalido("Elige si es por unidad o por paquete");
			}
			if (l.cantidad() == null || l.cantidad() <= 0) {
				throw invalido("La cantidad debe ser mayor a 0");
			}
			if (l.cantidad() > MAX_CANTIDAD) {
				throw invalido("Revisa la cantidad: máximo 10,000");
			}
			if (l.motivo() != null && l.motivo().trim().length() > 200) {
				throw invalido("El motivo es muy largo (máximo 200)");
			}
		}
	}

	private static void revisarDatosVale(ValeRequest vale) {
		if (vale == null) {
			return;
		}
		revisarMonto(vale.monto());
		if (!"Paola".equals(vale.autorizo()) && !"Oscar".equals(vale.autorizo())) {
			throw invalido("Elige quién autorizó el descuento");
		}
		String motivo = vale.motivo() == null ? "" : vale.motivo().trim();
		if (motivo.length() < 3) {
			throw invalido("Escribe el motivo del descuento");
		}
		if (motivo.length() > 150) {
			throw invalido("El motivo es muy largo (máximo 150)");
		}
	}

	private static void revisarMonto(BigDecimal monto) {
		if (monto == null || monto.signum() <= 0) {
			throw invalido("Escribe el monto del descuento");
		}
		if (monto.compareTo(MAX_VALE) > 0) {
			throw invalido("Revisa el monto del descuento");
		}
		if (monto.stripTrailingZeros().scale() > Dinero.DECIMALES) {
			throw invalido("El monto solo puede tener centavos (2 decimales)");
		}
	}

	private static boolean esUuid(String texto) {
		try {
			return texto != null && UUID.fromString(texto).toString().equalsIgnoreCase(texto);
		} catch (IllegalArgumentException e) {
			return false;
		}
	}

	private static BusinessException invalido(String mensaje) {
		return BusinessException.badRequest(DATOS, mensaje);
	}
}
