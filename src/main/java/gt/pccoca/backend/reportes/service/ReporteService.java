package gt.pccoca.backend.reportes.service;

import gt.pccoca.backend.caja.service.CajaService;
import gt.pccoca.backend.compras.entity.Compra;
import gt.pccoca.backend.compras.entity.EstadoReclamo;
import gt.pccoca.backend.compras.entity.LineaCompra;
import gt.pccoca.backend.compras.entity.Reclamo;
import gt.pccoca.backend.compras.repository.CompraRepository;
import gt.pccoca.backend.compras.repository.ReclamoRepository;
import gt.pccoca.backend.devoluciones.entity.Devolucion;
import gt.pccoca.backend.devoluciones.entity.EstadoDevuelto;
import gt.pccoca.backend.devoluciones.entity.LineaDevolucion;
import gt.pccoca.backend.devoluciones.repository.DevolucionRepository;
import gt.pccoca.backend.inventario.entity.MovimientoInventario;
import gt.pccoca.backend.inventario.entity.TipoMovimiento;
import gt.pccoca.backend.inventario.repository.MovimientoInventarioRepository;
import gt.pccoca.backend.pendientes.entity.Cargo;
import gt.pccoca.backend.pendientes.repository.CargoRepository;
import gt.pccoca.backend.pendientes.repository.PagoCuentaRepository;
import gt.pccoca.backend.procesos.entity.Entrada;
import gt.pccoca.backend.procesos.entity.Proceso;
import gt.pccoca.backend.procesos.repository.ProcesoRepository;
import gt.pccoca.backend.productos.entity.Categoria;
import gt.pccoca.backend.productos.entity.Presentacion;
import gt.pccoca.backend.productos.entity.Producto;
import gt.pccoca.backend.productos.repository.ProductoRepository;
import gt.pccoca.backend.proveedores.entity.Proveedor;
import gt.pccoca.backend.proveedores.repository.ProveedorRepository;
import gt.pccoca.backend.reportes.dto.Reporte;
import gt.pccoca.backend.shared.money.Dinero;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import gt.pccoca.backend.ventas.entity.Comprobante;
import gt.pccoca.backend.ventas.entity.LineaComprobante;
import gt.pccoca.backend.ventas.entity.LineaConProducto;
import gt.pccoca.backend.ventas.repository.ComprobanteRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Collator;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reporte mensual de Paola (Librería, Varios y Trámites) u Oscar (Tecnología y Servicios), igual
 * que armarReporte del front: ventas cobradas por línea (con vales, devoluciones y lo cobrado de
 * Pendientes), costo real de lo vendido, gastos, mermas, vales, devoluciones, reclamos y compras.
 */
@Service
public class ReporteService {

	private static final int TOP = 5;
	private static final Map<Categoria, String> ETIQUETA = Map.of(Categoria.LIBRERIA, "Librería", Categoria.VARIOS,
			"Productos Varios", Categoria.TECNOLOGIA, "Tecnología");

	private final ProductoRepository productos;
	private final ComprobanteRepository comprobantes;
	private final DevolucionRepository devoluciones;
	private final CargoRepository cargos;
	private final PagoCuentaRepository pagos;
	private final MovimientoInventarioRepository movimientos;
	private final ProcesoRepository procesos;
	private final ReclamoRepository reclamos;
	private final CompraRepository compras;
	private final ProveedorRepository proveedores;
	private final GastoService gastos;
	private final CajaService caja;

	public ReporteService(ProductoRepository productos, ComprobanteRepository comprobantes,
			DevolucionRepository devoluciones, CargoRepository cargos, PagoCuentaRepository pagos,
			MovimientoInventarioRepository movimientos, ProcesoRepository procesos, ReclamoRepository reclamos,
			CompraRepository compras, ProveedorRepository proveedores, GastoService gastos, CajaService caja) {
		this.productos = productos;
		this.comprobantes = comprobantes;
		this.devoluciones = devoluciones;
		this.cargos = cargos;
		this.pagos = pagos;
		this.movimientos = movimientos;
		this.procesos = procesos;
		this.reclamos = reclamos;
		this.compras = compras;
		this.proveedores = proveedores;
		this.gastos = gastos;
		this.caja = caja;
	}

	/** El reporte del mes con la comparación contra el mes anterior. */
	@Transactional(readOnly = true)
	public Reporte obtener(UsuarioActual yo, String mes) {
		String dueno = GastoService.dueno(yo);
		YearMonth m = gastos.mes(mes);
		Contexto ctx = new Contexto(dueno, productos.findAll());
		Reporte actual = armar(ctx, m);
		Reporte previo = armar(ctx, m.minusMonths(1));
		return new Reporte(actual.dueno(), actual.mes(), actual.lineas(), actual.ventasProductos(), actual.servicios(),
				actual.ingresos(), actual.costoVendido(), actual.gananciaProductos(), actual.lineasSinCosto(),
				actual.gastos(), actual.gananciaNeta(), new Reporte.Anterior(previo.ingresos(), previo.gananciaNeta()),
				actual.top(), actual.sinMovimiento(), actual.mermas(), actual.descuentos(), actual.devoluciones(),
				actual.reclamos(), actual.compras(), actual.porEmpleado(), actual.dias(), actual.cobradoPendientes(),
				actual.externos());
	}

	// ─── Lo que no cambia entre el mes y el anterior ───

	private static final class Contexto {

		final String dueno;
		final Set<Categoria> mias;
		final List<Producto> todos;
		final Map<UUID, Producto> porId;
		final Map<String, Producto> porCodigo;

		Contexto(String dueno, List<Producto> todos) {
			this.dueno = dueno;
			this.mias = categoriasDe(dueno);
			this.todos = todos;
			this.porId = todos.stream().collect(Collectors.toMap(Producto::getId, Function.identity()));
			this.porCodigo = new HashMap<>();
			todos.forEach(p -> porCodigo.putIfAbsent(p.getCodigo(), p));
		}

		private static Set<Categoria> categoriasDe(String dueno) {
			Set<Categoria> s = EnumSet.noneOf(Categoria.class);
			for (Categoria c : Categoria.values()) {
				if (c.dueno().valor().equals(dueno)) {
					s.add(c);
				}
			}
			return s;
		}

		Producto de(UUID productoId, String codigo) {
			return productoId != null ? porId.get(productoId) : porCodigo.get(codigo);
		}

		boolean mio(Producto p) {
			return p != null && mias.contains(p.getCategoria());
		}

		boolean paola() {
			return "paola".equals(dueno);
		}
	}

	// ─── Lo que se va sumando en el mes ───

	private static final class Cuenta {

		final Map<Categoria, BigDecimal> ventasLinea = new EnumMap<>(Categoria.class);
		BigDecimal costoVendido = BigDecimal.ZERO;
		int lineasSinCosto;
		final Map<UUID, Reporte.Top> top = new LinkedHashMap<>();
		final Set<UUID> conMovimiento = new HashSet<>();

		void linea(Categoria c, BigDecimal monto) {
			ventasLinea.merge(c, monto, BigDecimal::add);
		}

		void costo(BigDecimal unitario, int cantidad) {
			if (unitario == null) {
				lineasSinCosto++;
			} else {
				costoVendido = costoVendido.add(unitario.multiply(BigDecimal.valueOf(cantidad)));
			}
		}

		void vendido(Producto p, Presentacion presentacion, int cantidad, BigDecimal monto) {
			Reporte.Top antes = top.getOrDefault(p.getId(),
					new Reporte.Top(p.getId(), p.getCodigo(), p.getNombre(), 0, BigDecimal.ZERO));
			top.put(p.getId(), new Reporte.Top(p.getId(), p.getCodigo(), p.getNombre(),
					antes.cantidad() + unidades(p, presentacion, cantidad), Dinero.redondear(antes.monto().add(monto))));
			conMovimiento.add(p.getId());
		}
	}

	static int unidades(Producto p, Presentacion presentacion, int cantidad) {
		return presentacion == Presentacion.PAQUETE && p.esFraccionable() ? cantidad * p.getUnidadesPorPaquete()
				: cantidad;
	}

	static BigDecimal costoActual(Producto p, Presentacion presentacion) {
		return presentacion == Presentacion.PAQUETE ? p.getCostoPaquete() : p.getCosto();
	}

	static BigDecimal precioActual(Producto p, Presentacion presentacion) {
		BigDecimal precio = presentacion == Presentacion.PAQUETE ? p.getPrecioPaquete() : p.getPrecio();
		return precio == null ? BigDecimal.ZERO : precio;
	}

	private static BigDecimal costoDe(Producto p, LineaConProducto l) {
		return l.getCostoUnitario() != null ? l.getCostoUnitario() : costoActual(p, l.getPresentacion());
	}

	private static BigDecimal suma(List<BigDecimal> montos) {
		return Dinero.redondear(montos.stream().reduce(BigDecimal.ZERO, BigDecimal::add));
	}

	private Reporte armar(Contexto ctx, YearMonth mes) {
		HoraGuatemala.RangoFechas rango = HoraGuatemala.rangoDelMes(mes);
		Instant desde = rango.desde();
		Instant hasta = rango.hasta();
		Cuenta cuenta = new Cuenta();

		Ventas ventas = ventas(ctx, cuenta, desde, hasta);
		Reporte.Devoluciones dev = devoluciones(ctx, cuenta, desde, hasta);
		Cobrado cobrado = cobros(ctx, cuenta, desde, hasta);
		BigDecimal cobradoLibre = cobrado.libre();

		List<Reporte.Linea> lineas = new ArrayList<>();
		for (Categoria c : ctx.mias) {
			lineas.add(new Reporte.Linea(ETIQUETA.get(c), Dinero.redondear(cuenta.ventasLinea.getOrDefault(c, BigDecimal.ZERO))));
		}
		if (ctx.paola() && cobradoLibre.signum() > 0) {
			lineas.add(new Reporte.Linea("Otros cobros de pendientes", cobradoLibre));
		}
		BigDecimal ventasProductos = suma(lineas.stream().map(Reporte.Linea::monto).toList());

		List<Proceso> entregados = procesos.findByTipoAndEntregaFechaGreaterThanEqualAndEntregaFechaLessThan(
				ctx.paola() ? Entrada.TRAMITE : Entrada.SERVICIO, desde, hasta).stream()
				.filter(p -> p.getCobroTotal() != null).toList();
		// Lo cobrado al entregar, más lo que pagaron este mes de lo que quedó en Pendientes.
		Reporte.Servicios servicios = new Reporte.Servicios(ctx.paola() ? "Trámites" : "Servicios técnicos",
				Dinero.redondear(suma(entregados.stream().map(Proceso::cobradoAlEntregar).toList())
						.add(cobrado.deProcesos())),
				entregados.size());

		List<UUID> suyos = ctx.todos.stream().filter(ctx::mio).map(Producto::getId).toList();
		List<Reporte.GastoItem> items = gastos.delMes(ctx.dueno, mes.toString());
		BigDecimal insumos = suyos.isEmpty() ? BigDecimal.ZERO
				: suma(movimientos.delTipoEntre(TipoMovimiento.CONSUMO_INTERNO, desde, hasta, suyos).stream()
						.map(m -> {
							Producto p = ctx.porId.get(m.getProductoId());
							BigDecimal c = m.getCostoUnitario() != null ? m.getCostoUnitario()
									: costoActual(p, m.getPresentacion());
							return c == null ? BigDecimal.ZERO : c.multiply(BigDecimal.valueOf(Math.abs(m.getCantidad())));
						}).toList());
		BigDecimal totalGastos = suma(List.of(suma(items.stream().map(Reporte.GastoItem::monto).toList()), insumos));
		BigDecimal adelantado = suma(items.stream().map(Reporte.GastoItem::adelantado).toList());
		BigDecimal pendiente = suma(items.stream().map(Reporte.GastoItem::pendiente).toList());

		BigDecimal costoVendido = Dinero.redondear(cuenta.costoVendido);
		BigDecimal ingresos = Dinero.redondear(ventasProductos.add(servicios.monto()));
		BigDecimal gananciaProductos = Dinero.redondear(ventasProductos.subtract(costoVendido));
		BigDecimal gananciaNeta = Dinero.redondear(gananciaProductos.add(servicios.monto()).subtract(totalGastos));

		Collator orden = Collator.getInstance(Locale.of("es"));
		return new Reporte(ctx.dueno, mes.toString(), lineas, ventasProductos, servicios, ingresos, costoVendido,
				gananciaProductos, cuenta.lineasSinCosto, new Reporte.Gastos(items, insumos, totalGastos, adelantado, pendiente), gananciaNeta,
				new Reporte.Anterior(BigDecimal.ZERO, BigDecimal.ZERO),
				cuenta.top.values().stream().sorted(Comparator.comparingInt(Reporte.Top::cantidad).reversed()
						.thenComparing(Reporte.Top::monto, Comparator.reverseOrder())).limit(TOP).toList(),
				ctx.todos.stream().filter(p -> p.isActivo() && ctx.mio(p) && !cuenta.conMovimiento.contains(p.getId()))
						.sorted((a, b) -> orden.compare(a.getNombre(), b.getNombre()))
						.map(p -> new Reporte.SinMovimiento(p.getId(), p.getCodigo(), p.getNombre())).toList(),
				mermas(ctx, desde, hasta, suyos), ventas.descuentos(), dev, reclamos(ctx.dueno, desde, hasta),
				compras(ctx, desde, hasta), ventas.porEmpleado(), ventas.dias(), cobrado.total(),
				ctx.paola() ? new Reporte.Externos(caja.fueraDelSistema(mes)) : null);
	}

	// ─── 1. Ventas de mostrador (lo cobrado de verdad: si hubo vale, ya sin su parte) ───

	private record Ventas(Reporte.Descuentos descuentos, List<Reporte.VentaEmpleado> porEmpleado, Reporte.Dias dias) {
	}

	private Ventas ventas(Contexto ctx, Cuenta cuenta, Instant desde, Instant hasta) {
		List<Reporte.Descuento> lista = new ArrayList<>();
		Map<String, BigDecimal> porAutorizo = new LinkedHashMap<>();
		porAutorizo.put("Paola", BigDecimal.ZERO);
		porAutorizo.put("Oscar", BigDecimal.ZERO);
		Map<UUID, Reporte.VentaEmpleado> empleados = new LinkedHashMap<>();
		Map<LocalDate, Reporte.Dia> dias = new TreeMap<>();
		for (Comprobante v : comprobantes.entre(desde, hasta)) {
			BigDecimal deEsta = BigDecimal.ZERO;
			BigDecimal descuentoMio = BigDecimal.ZERO;
			for (LineaComprobante l : v.getLineas()) {
				Producto p = ctx.de(l.getProductoId(), l.getCodigo());
				if (!ctx.mio(p)) {
					continue;
				}
				BigDecimal descuento = l.getDescuento() == null ? BigDecimal.ZERO : l.getDescuento();
				BigDecimal cobrado = l.getSubtotal().subtract(descuento);
				descuentoMio = descuentoMio.add(descuento);
				deEsta = deEsta.add(cobrado);
				cuenta.linea(p.getCategoria(), cobrado);
				cuenta.costo(costoDe(p, l), l.getCantidad());
				cuenta.vendido(p, l.getPresentacion(), l.getCantidad(), cobrado);
			}
			if (v.getValeMonto() != null && descuentoMio.signum() > 0) {
				BigDecimal monto = Dinero.redondear(descuentoMio);
				porAutorizo.merge(v.getValeAutorizo(), monto, BigDecimal::add);
				lista.add(new Reporte.Descuento(v.getFecha(), v.getId(), monto, v.getValeAutorizo(), v.getValeMotivo(),
						v.getAtendio()));
			}
			if (deEsta.signum() > 0) {
				Reporte.VentaEmpleado e = empleados.getOrDefault(v.getUsuarioId(),
						new Reporte.VentaEmpleado(v.getAtendio(), BigDecimal.ZERO, 0));
				empleados.put(v.getUsuarioId(),
						new Reporte.VentaEmpleado(e.nombre(), Dinero.redondear(e.total().add(deEsta)), e.ventas() + 1));
				LocalDate dia = HoraGuatemala.diaDe(v.getFecha());
				Reporte.Dia d = dias.getOrDefault(dia, new Reporte.Dia(dia.toString(), BigDecimal.ZERO, 0));
				dias.put(dia, new Reporte.Dia(d.dia(), Dinero.redondear(d.total().add(deEsta)), d.ventas() + 1));
			}
		}
		lista.sort(Comparator.comparing(Reporte.Descuento::fecha).reversed());
		Reporte.Dias mejorYFlojo = dias.isEmpty() ? new Reporte.Dias(null, null)
				: new Reporte.Dias(dias.values().stream().max(Comparator.comparing(Reporte.Dia::total)).orElseThrow(),
						dias.values().stream().min(Comparator.comparing(Reporte.Dia::total)).orElseThrow());
		return new Ventas(
				new Reporte.Descuentos(lista.size(), suma(lista.stream().map(Reporte.Descuento::monto).toList()),
						porAutorizo, lista),
				empleados.values().stream().sorted(Comparator.comparing(Reporte.VentaEmpleado::total).reversed()).toList(),
				mejorYFlojo);
	}

	// ─── 2. Devoluciones: lo devuelto resta y lo que se llevó a cambio suma ───

	private Reporte.Devoluciones devoluciones(Contexto ctx, Cuenta cuenta, Instant desde, Instant hasta) {
		int cantidad = 0;
		BigDecimal valorDevuelto = BigDecimal.ZERO;
		int defectuosos = 0;
		BigDecimal diferenciaPagada = BigDecimal.ZERO;
		int fueraDePlazo = 0;
		for (Devolucion x : devoluciones.findByFechaGreaterThanEqualOrderByFechaDesc(desde)) {
			if (!x.getFecha().isBefore(hasta)) {
				continue;
			}
			boolean toca = false;
			BigDecimal llevoMio = BigDecimal.ZERO;
			for (LineaDevolucion l : x.getLineas()) {
				Producto p = ctx.de(l.getProductoId(), l.getCodigo());
				if (!ctx.mio(p)) {
					continue;
				}
				toca = true;
				if (l.esDevuelto()) {
					cuenta.linea(p.getCategoria(), l.getSubtotal().negate());
					valorDevuelto = valorDevuelto.add(l.getSubtotal());
					if (l.getEstado() == EstadoDevuelto.BUEN_ESTADO) {
						// En buen estado vuelve al stock: deja de ser costo de lo vendido.
						BigDecimal c = costoDe(p, l);
						if (c != null) {
							cuenta.costoVendido = cuenta.costoVendido
									.subtract(c.multiply(BigDecimal.valueOf(l.getCantidad())));
						}
					} else {
						defectuosos += l.getCantidad();
					}
				} else {
					llevoMio = llevoMio.add(l.getSubtotal());
					cuenta.linea(p.getCategoria(), l.getSubtotal());
					cuenta.costo(costoDe(p, l), l.getCantidad());
					cuenta.vendido(p, l.getPresentacion(), l.getCantidad(), l.getSubtotal());
				}
			}
			if (x.getTotalLlevo() != null && x.getTotalLlevo().signum() > 0 && x.getDiferencia() != null) {
				diferenciaPagada = diferenciaPagada
						.add(x.getDiferencia().multiply(llevoMio).divide(x.getTotalLlevo(), 6, RoundingMode.HALF_UP));
			}
			if (toca) {
				cantidad++;
				if (x.getAutorizoPor() != null) {
					fueraDePlazo++;
				}
			}
		}
		return new Reporte.Devoluciones(cantidad, Dinero.redondear(valorDevuelto), defectuosos,
				Dinero.redondear(diferenciaPagada), fueraDePlazo);
	}

	// ─── 3. Pendientes: cuentan cuando se pagan (lo que se cobró este mes) ───

	/** Lo cobrado de Pendientes que le toca, y de eso lo de cargos sin producto (impresiones…), que es de Paola. */
	private record Cobrado(BigDecimal total, BigDecimal libre, BigDecimal deProcesos) {
	}

	private Cobrado cobros(Contexto ctx, Cuenta cuenta, Instant desde, Instant hasta) {
		List<Cargo> todos = cargos.findAll();
		Map<UUID, Cargo> porId = todos.stream().collect(Collectors.toMap(Cargo::getId, Function.identity()));
		Map<UUID, String> responsable = procesos.findAllById(todos.stream().map(Cargo::getProcesoId)
				.filter(Objects::nonNull).collect(Collectors.toSet())).stream()
				.collect(Collectors.toMap(Proceso::getId, Proceso::getResponsable));
		String dueno = ctx.paola() ? "paola" : "oscar";
		BigDecimal libre = BigDecimal.ZERO;
		BigDecimal deProcesos = BigDecimal.ZERO;
		BigDecimal total = BigDecimal.ZERO;
		for (CobrosDeCargos.Cobro cobro : CobrosDeCargos.calcular(todos, pagos.findAll())) {
			if (cobro.fecha().isBefore(desde) || !cobro.fecha().isBefore(hasta)) {
				continue;
			}
			Cargo c = porId.get(cobro.cargoId());
			// Lo que quedó debiendo de un trámite o servicio: cuenta como trámite o servicio de su dueño.
			if (c.getProcesoId() != null) {
				if (dueno.equals(responsable.get(c.getProcesoId()))) {
					deProcesos = deProcesos.add(cobro.monto());
				}
				continue;
			}
			Producto p = c.getProductoId() == null ? null : ctx.porId.get(c.getProductoId());
			if (p == null) {
				if (ctx.paola()) {
					libre = libre.add(cobro.monto());
				}
				continue;
			}
			if (!ctx.mio(p)) {
				continue;
			}
			total = total.add(cobro.monto());
			cuenta.linea(p.getCategoria(), cobro.monto());
			BigDecimal costo = c.getCostoUnitario() != null ? c.getCostoUnitario() : p.getCosto();
			if (costo == null) {
				cuenta.lineasSinCosto++;
			} else {
				BigDecimal proporcion = cobro.monto().divide(c.total(), 6, RoundingMode.HALF_UP);
				cuenta.costoVendido = cuenta.costoVendido
						.add(costo.multiply(BigDecimal.valueOf(c.getCantidad())).multiply(proporcion));
			}
			if (cobro.completo()) {
				cuenta.vendido(p, Presentacion.UNIDAD, c.getCantidad(), c.total());
			}
		}
		// Se llevó algo fiado este mes: el producto sí tuvo movimiento.
		for (Cargo c : todos) {
			Producto p = c.getProductoId() == null ? null : ctx.porId.get(c.getProductoId());
			if (ctx.mio(p) && !c.getFecha().isBefore(desde) && c.getFecha().isBefore(hasta)) {
				cuenta.conMovimiento.add(p.getId());
			}
		}
		return new Cobrado(Dinero.redondear(total.add(libre).add(deProcesos)), Dinero.redondear(libre),
				Dinero.redondear(deProcesos));
	}

	// ─── Mermas (a precio de venta, sección 15.4), reclamos y compras ───

	private Reporte.Mermas mermas(Contexto ctx, Instant desde, Instant hasta, List<UUID> suyos) {
		if (suyos.isEmpty()) {
			return new Reporte.Mermas(List.of(), 0, BigDecimal.ZERO);
		}
		int unidades = 0;
		List<Reporte.Merma> lista = new ArrayList<>();
		List<MovimientoInventario> mermas = new ArrayList<>(movimientos.delTipoEntre(TipoMovimiento.MERMA, desde, hasta,
				suyos));
		mermas.sort(Comparator.comparing(MovimientoInventario::getFecha).reversed());
		for (MovimientoInventario m : mermas) {
			Producto p = ctx.porId.get(m.getProductoId());
			int cantidad = Math.abs(m.getCantidad());
			unidades += unidades(p, m.getPresentacion(), cantidad);
			lista.add(new Reporte.Merma(m.getFecha(), p.getNombre(), m.getPresentacion(), cantidad, m.getDetalle(),
					m.getRegistradoPor(),
					Dinero.redondear(precioActual(p, m.getPresentacion()).multiply(BigDecimal.valueOf(cantidad)))));
		}
		return new Reporte.Mermas(lista, unidades, suma(lista.stream().map(Reporte.Merma::valor).toList()));
	}

	private Reporte.Reclamos reclamos(String dueno, Instant desde, Instant hasta) {
		int pendientes = 0;
		BigDecimal valorPendiente = BigDecimal.ZERO;
		int repuestos = 0;
		BigDecimal reembolsado = BigDecimal.ZERO;
		BigDecimal perdida = BigDecimal.ZERO;
		for (Reclamo r : reclamos.findByAdmin(dueno)) {
			BigDecimal valor = r.getCostoUnitario().multiply(BigDecimal.valueOf(r.getCantidad()));
			if (r.getEstado() == EstadoReclamo.PENDIENTE) {
				pendientes++;
				valorPendiente = valorPendiente.add(valor);
				continue;
			}
			Instant resuelto = r.getResueltoFecha();
			if (resuelto == null || resuelto.isBefore(desde) || !resuelto.isBefore(hasta)) {
				continue;
			}
			switch (r.getEstado()) {
				case REPUESTO -> repuestos++;
				case REEMBOLSADO -> reembolsado = reembolsado.add(r.getMonto() != null ? r.getMonto() : valor);
				case PERDIDA -> perdida = perdida.add(valor);
				default -> {
					// Pendiente ya se contó arriba.
				}
			}
		}
		return new Reporte.Reclamos(pendientes, Dinero.redondear(valorPendiente), repuestos,
				Dinero.redondear(reembolsado), Dinero.redondear(perdida));
	}

	/** Solo las líneas de sus categorías. */
	private Reporte.Compras compras(Contexto ctx, Instant desde, Instant hasta) {
		Map<UUID, BigDecimal> porProveedor = new LinkedHashMap<>();
		int cantidad = 0;
		for (Compra c : compras.findByFechaGreaterThanEqualAndFechaLessThan(desde, hasta)) {
			BigDecimal total = BigDecimal.ZERO;
			for (LineaCompra l : c.getLineas()) {
				if (ctx.mio(ctx.porId.get(l.getProductoId()))) {
					total = total.add(l.getSubtotal());
				}
			}
			if (total.signum() <= 0) {
				continue;
			}
			cantidad++;
			porProveedor.merge(c.getProveedorId(), total, BigDecimal::add);
		}
		Map<UUID, String> nombres = proveedores.findAllById(porProveedor.keySet()).stream()
				.collect(Collectors.toMap(Proveedor::getId, Proveedor::getNombre));
		List<Reporte.PorProveedor> lista = porProveedor.entrySet().stream()
				.map(e -> new Reporte.PorProveedor(nombres.getOrDefault(e.getKey(), "Proveedor"),
						Dinero.redondear(e.getValue())))
				.sorted(Comparator.comparing(Reporte.PorProveedor::total).reversed()).toList();
		return new Reporte.Compras(suma(lista.stream().map(Reporte.PorProveedor::total).toList()), cantidad, lista);
	}
}
