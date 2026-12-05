package gt.pccoca.backend.compras.service;

import gt.pccoca.backend.compras.dto.AvisoCosto;
import gt.pccoca.backend.compras.dto.CompraRequest;
import gt.pccoca.backend.compras.dto.CompraResponse;
import gt.pccoca.backend.compras.dto.ResultadoCompra;
import gt.pccoca.backend.compras.entity.Compra;
import gt.pccoca.backend.compras.entity.LineaCompra;
import gt.pccoca.backend.compras.entity.Reclamo;
import gt.pccoca.backend.compras.repository.CompraRepository;
import gt.pccoca.backend.compras.repository.ReclamoRepository;
import gt.pccoca.backend.inventario.entity.TipoMovimiento;
import gt.pccoca.backend.inventario.service.StockService;
import gt.pccoca.backend.productos.entity.Presentacion;
import gt.pccoca.backend.productos.entity.Producto;
import gt.pccoca.backend.productos.repository.ProductoRepository;
import gt.pccoca.backend.proveedores.entity.Proveedor;
import gt.pccoca.backend.proveedores.repository.ProveedorRepository;
import gt.pccoca.backend.proveedores.service.ProveedorService;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.idempotency.IdempotenciaService;
import gt.pccoca.backend.shared.money.Dinero;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registrar compra (pantalla 19), todo o nada:
 * <ul>
 * <li>Suma al stock lo que llegó bueno; el costo pasa a ser el de esta compra (último costo) y
 * lo que quedaba a otro costo se guarda como lote anterior, para venderse primero.</li>
 * <li>Lo dañado no entra al stock: queda como reclamo pendiente con el proveedor.</li>
 * <li>Paola solo compra productos de Librería y Varios; Oscar, de Tecnología.</li>
 * </ul>
 * Los productos se bloquean en el mismo orden que en las ventas (por id): no se traban.
 */
@Service
public class CompraService {

	public static final int DIAS_ATRAS = 30;
	public static final int MAX_LINEAS = 100;
	static final String NO_EXISTE = "Uno de los productos ya no existe";

	private final CompraRepository compras;
	private final ReclamoRepository reclamos;
	private final ProveedorRepository proveedores;
	private final ProductoRepository productos;
	private final StockService stock;
	private final IdempotenciaService idempotencia;
	private final HoraGuatemala hora;

	public CompraService(CompraRepository compras, ReclamoRepository reclamos, ProveedorRepository proveedores,
			ProductoRepository productos, StockService stock, IdempotenciaService idempotencia, HoraGuatemala hora) {
		this.compras = compras;
		this.reclamos = reclamos;
		this.proveedores = proveedores;
		this.productos = productos;
		this.stock = stock;
		this.idempotencia = idempotencia;
		this.hora = hora;
	}

	/** Con la misma Idempotency-Key, el doble clic no registra dos veces. */
	@Transactional
	public ResultadoCompra registrar(UsuarioActual yo, CompraRequest datos, String clave) {
		revisar(datos);
		return idempotencia.ejecutar(yo.id(), "compra", clave, datos, ResultadoCompra.class, () -> comprar(yo, datos));
	}

	/** Lo mismo, dentro de otra operación (revisar el paquete de un pedido). */
	@Transactional(propagation = Propagation.MANDATORY)
	public ResultadoCompra registrarDentro(UsuarioActual yo, CompraRequest datos) {
		revisar(datos);
		return comprar(yo, datos);
	}

	/** El proveedor, si surte algo de este admin; si no existe o no le toca: 404. */
	public Proveedor proveedorDe(UsuarioActual yo, String id) {
		BusinessException noExiste = BusinessException.notFound("Ese proveedor ya no existe");
		return proveedores.findById(Revisar.id(id, noExiste))
				.filter(p -> ProveedorService.esSuyo(yo, p))
				.orElseThrow(() -> noExiste);
	}

	private ResultadoCompra comprar(UsuarioActual yo, CompraRequest datos) {
		Proveedor proveedor = proveedorDe(yo, datos.proveedorId());
		if (!proveedor.isActivo()) {
			throw BusinessException.conflict("PROVEEDOR_INACTIVO", "Ese proveedor está inactivo");
		}
		LocalDate dia = Revisar.fecha(datos.fecha());
		LocalDate hoy = hora.hoy();
		if (dia.isAfter(hoy)) {
			throw Revisar.invalido("La fecha de recepción no puede ser futura");
		}
		if (dia.isBefore(hoy.minusDays(DIAS_ATRAS))) {
			throw Revisar.invalido("Solo se pueden registrar compras de los últimos 30 días");
		}

		Set<UUID> ids = new LinkedHashSet<>();
		Set<String> vistas = new HashSet<>();
		for (CompraRequest.Linea l : datos.lineas()) {
			UUID id = UUID.fromString(l.productoId());
			ids.add(id);
			if (!vistas.add(id + "|" + l.presentacion())) {
				throw Revisar.invalido("Un producto está repetido en la lista: suma las cantidades");
			}
		}
		// Mismo orden de bloqueo que las ventas: por id.
		Map<UUID, Producto> porId = productos.findConBloqueoOrdenados(new ArrayList<>(ids)).stream()
				.filter(p -> p.getCategoria().laAdministra(yo.rol()))
				.collect(Collectors.toMap(Producto::getId, Function.identity()));

		// Si es de hoy, la hora actual; si es de otro día, mediodía de ese día.
		Instant fecha = dia.equals(hoy) ? hora.ahora()
				: dia.atTime(LocalTime.NOON).atZone(HoraGuatemala.ZONA).toInstant();
		String factura = Revisar.opcional(datos.factura(), 40);
		Compra compra = new Compra(proveedor.getId(), yo.rol().valor(), fecha, factura, yo.id(), yo.nombre());
		String detalle = factura == null ? proveedor.getNombre() : proveedor.getNombre() + " · " + factura;
		List<AvisoCosto> avisos = new ArrayList<>();

		for (CompraRequest.Linea l : datos.lineas()) {
			Producto p = porId.get(UUID.fromString(l.productoId()));
			if (p == null) {
				throw BusinessException.conflict("PRODUCTO_NO_DISPONIBLE", NO_EXISTE);
			}
			Presentacion presentacion = Presentacion.desde(l.presentacion());
			if (presentacion == Presentacion.PAQUETE && !p.esFraccionable()) {
				throw Revisar.invalido(p.getNombre() + " no se maneja por caja");
			}
			BigDecimal costo = Dinero.redondear(l.costoUnitario());
			AvisoCosto aviso = aplicar(p, presentacion, l.cantidad(), costo, detalle, yo);
			if (aviso != null) {
				avisos.add(aviso);
			}
			// Si el producto no tenía proveedor, queda con este.
			if (p.getProveedorId() == null) {
				p.setProveedorId(proveedor.getId());
			}
			compra.agregar(new LineaCompra(p.getId(), presentacion, l.cantidad(), l.danadas(), costo,
					Dinero.multiplicar(costo, (long) l.cantidad() + l.danadas())));
		}
		compra.setTotal(Dinero.redondear(compra.getLineas().stream()
				.map(LineaCompra::getSubtotal)
				.reduce(BigDecimal.ZERO, BigDecimal::add)));
		compras.save(compra);

		int cuantos = 0;
		for (int i = 0; i < datos.lineas().size(); i++) {
			CompraRequest.Linea l = datos.lineas().get(i);
			if (l.danadas() > 0) {
				LineaCompra lc = compra.getLineas().get(i);
				reclamos.save(new Reclamo(proveedor.getId(), compra.getAdmin(), compra.getId(), lc.getProductoId(),
						lc.getPresentacion(), l.danadas(), lc.getCostoUnitario(),
						Revisar.opcional(l.motivoDano(), 120), fecha));
				cuantos++;
			}
		}
		return new ResultadoCompra(CompraResponse.de(compra), avisos, cuantos);
	}

	/**
	 * Lo que hace una línea en el producto: guarda lo anterior como lote si el costo cambió, suma
	 * lo bueno y deja el costo de esta compra (por caja: el de la caja y, de ahí, el de la unidad).
	 * Si el costo cambió, devuelve el aviso con la ganancia que queda con el precio actual.
	 */
	private AvisoCosto aplicar(Producto p, Presentacion presentacion, int cantidad, BigDecimal costo, String detalle,
			UsuarioActual yo) {
		boolean porCaja = presentacion == Presentacion.PAQUETE;
		BigDecimal costoUnidad = porCaja
				? costo.divide(BigDecimal.valueOf(p.getUnidadesPorPaquete()), Dinero.DECIMALES, RoundingMode.HALF_UP)
				: costo;
		BigDecimal antesCaja = p.getCostoPaquete();
		BigDecimal antesUnidad = p.getCosto();

		StockService.guardarLoteAnterior(p, costoUnidad);
		stock.meter(p, presentacion, cantidad, TipoMovimiento.COMPRA, detalle, costo, yo);
		p.setCosto(costoUnidad);
		if (porCaja) {
			p.setCostoPaquete(costo);
		}

		// Si la caja se vende, el aviso es por caja; si no (solo se guarda en bodega), por unidad.
		if (porCaja && p.seVendeLaCaja()) {
			return aviso(p, Presentacion.PAQUETE, antesCaja, costo,
					p.getPrecioPaquete() == null ? Dinero.CERO : p.getPrecioPaquete(), p.getProgramadoPrecioPaquete());
		}
		return aviso(p, Presentacion.UNIDAD, antesUnidad, costoUnidad, p.getPrecio(), p.getProgramadoPrecio());
	}

	private static AvisoCosto aviso(Producto p, Presentacion presentacion, BigDecimal antes, BigDecimal ahora,
			BigDecimal precio, BigDecimal programado) {
		if (antes == null || antes.compareTo(ahora) == 0) {
			return null;
		}
		BigDecimal ganancia = precio.subtract(ahora);
		int porcentaje = precio.signum() <= 0 ? 0
				: ganancia.multiply(BigDecimal.valueOf(100)).divide(precio, 0, RoundingMode.HALF_UP).intValue();
		return new AvisoCosto(p.getId(), p.getNombre(), presentacion, antes, ahora, precio, Dinero.redondear(ganancia),
				porcentaje, p.unidadesAnteriores(), programado);
	}

	/** La forma de lo que llegó (lo mismo que valida el front). */
	private static void revisar(CompraRequest d) {
		if (d == null) {
			throw Revisar.invalido("Agrega al menos un producto");
		}
		if (d.proveedorId() == null || d.proveedorId().isBlank()) {
			throw Revisar.invalido("Elige el proveedor");
		}
		Revisar.fecha(d.fecha());
		Revisar.opcional(d.factura(), 40);
		if (d.lineas() == null || d.lineas().isEmpty()) {
			throw Revisar.invalido("Agrega al menos un producto");
		}
		if (d.lineas().size() > MAX_LINEAS) {
			throw Revisar.invalido("Máximo 100 productos por compra");
		}
		for (CompraRequest.Linea l : d.lineas()) {
			if (l == null) {
				throw Revisar.invalido("Agrega al menos un producto");
			}
			Revisar.id(l.productoId(), BusinessException.conflict("PRODUCTO_NO_DISPONIBLE", NO_EXISTE));
			if (!Revisar.esPresentacion(l.presentacion())) {
				throw Revisar.invalido("Elige si es por unidad o por caja");
			}
			int buenas = Revisar.cantidad(l.cantidad(), 0);
			int danadas = Revisar.cantidad(l.danadas(), 0);
			if (buenas + danadas == 0) {
				throw Revisar.invalido("Escribe cuántas llegaron");
			}
			Revisar.costo(l.costoUnitario());
			Revisar.opcional(l.motivoDano(), 120);
		}
	}
}
