package gt.pccoca.backend.panel.service;

import gt.pccoca.backend.comunicacion.repository.ComentarioRepository;
import gt.pccoca.backend.comunicacion.repository.RecordatorioRepository;
import gt.pccoca.backend.comunicacion.service.ReglasRecordatorio;
import gt.pccoca.backend.compras.entity.EstadoReclamo;
import gt.pccoca.backend.compras.repository.ReclamoRepository;
import gt.pccoca.backend.devoluciones.entity.Devolucion;
import gt.pccoca.backend.devoluciones.repository.DevolucionRepository;
import gt.pccoca.backend.inventario.entity.MovimientoInventario;
import gt.pccoca.backend.inventario.entity.TipoMovimiento;
import gt.pccoca.backend.inventario.repository.MovimientoInventarioRepository;
import gt.pccoca.backend.panel.dto.Panel;
import gt.pccoca.backend.pedidos.entity.EstadoPedido;
import gt.pccoca.backend.pedidos.repository.PedidoRepository;
import gt.pccoca.backend.pendientes.dto.ResumenPendientes;
import gt.pccoca.backend.pendientes.service.PendienteService;
import gt.pccoca.backend.procesos.entity.Entrada;
import gt.pccoca.backend.procesos.entity.Proceso;
import gt.pccoca.backend.procesos.repository.EntradaRepository;
import gt.pccoca.backend.procesos.repository.ProcesoRepository;
import gt.pccoca.backend.procesos.service.VistaProceso;
import gt.pccoca.backend.productos.entity.Categoria;
import gt.pccoca.backend.productos.entity.NivelStock;
import gt.pccoca.backend.productos.entity.Presentacion;
import gt.pccoca.backend.productos.entity.Producto;
import gt.pccoca.backend.productos.repository.ProductoRepository;
import gt.pccoca.backend.proveedores.repository.ProveedorRepository;
import gt.pccoca.backend.shared.Textos;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.money.Dinero;
import gt.pccoca.backend.shared.security.Rol;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import gt.pccoca.backend.ventas.dto.ComprobanteResponse;
import gt.pccoca.backend.ventas.entity.Comprobante;
import gt.pccoca.backend.ventas.entity.LineaComprobante;
import gt.pccoca.backend.ventas.repository.ComprobanteRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Números del menú y dashboards del empleado, de Paola y de Oscar. */
@Service
public class PanelService {

	private static final int ULTIMAS_VENTAS = 5;
	private static final int TOP_PRODUCTOS = 5;
	private static final int SIN_MOVIMIENTO = 6;
	private static final int DIAS_QUIETO = 30;
	private static final int DIAS_SEMANA = 7;
	private static final Duration ATRASADO = Duration.ofDays(7);

	private final ComprobanteRepository comprobantes;
	private final ProductoRepository productos;
	private final MovimientoInventarioRepository movimientos;
	private final ProcesoRepository procesos;
	private final EntradaRepository entradas;
	private final ComentarioRepository comentarios;
	private final RecordatorioRepository recordatorios;
	private final DevolucionRepository devoluciones;
	private final ReclamoRepository reclamos;
	private final PedidoRepository pedidos;
	private final ProveedorRepository proveedores;
	private final PendienteService pendientes;
	private final VistaProceso vista;
	private final NotificacionService notificaciones;
	private final HoraGuatemala hora;

	public PanelService(ComprobanteRepository comprobantes, ProductoRepository productos,
			MovimientoInventarioRepository movimientos, ProcesoRepository procesos, EntradaRepository entradas,
			ComentarioRepository comentarios, RecordatorioRepository recordatorios, DevolucionRepository devoluciones,
			ReclamoRepository reclamos, PedidoRepository pedidos, ProveedorRepository proveedores,
			PendienteService pendientes, VistaProceso vista, NotificacionService notificaciones, HoraGuatemala hora) {
		this.comprobantes = comprobantes;
		this.productos = productos;
		this.movimientos = movimientos;
		this.procesos = procesos;
		this.entradas = entradas;
		this.comentarios = comentarios;
		this.recordatorios = recordatorios;
		this.devoluciones = devoluciones;
		this.reclamos = reclamos;
		this.pedidos = pedidos;
		this.proveedores = proveedores;
		this.pendientes = pendientes;
		this.vista = vista;
		this.notificaciones = notificaciones;
		this.hora = hora;
	}

	// ─── Números del menú ───

	@Transactional(readOnly = true)
	public Map<String, Integer> contadores(UsuarioActual yo) {
		Map<String, Integer> c = new LinkedHashMap<>();
		if (yo.rol() == Rol.EMPLEADO) {
			c.put("pendientes", pendientes.resumen().cuentasConSaldo());
		} else {
			String rol = yo.rol().valor();
			Instant ahora = hora.ahora();
			c.put("entradas", (int) entradas.countByTipoAndLeidaFalseAndDescartadaFechaIsNull(tipoDe(yo.rol())));
			// Comentarios que todavía no abrió (al abrir la bandeja quedan "Vistos").
			c.put("comentarios", (int) comentarios.countByParaAndVistoIsNull(rol));
			c.put("recordatorios", (int) recordatorios.findByDueno(rol).stream()
					.filter(r -> ReglasRecordatorio.toca(r, ahora)).count());
		}
		c.put("notificaciones", notificaciones.sinLeer(yo));
		return c;
	}

	// ─── Dashboard del empleado ───

	@Transactional(readOnly = true)
	public Panel.ResumenEmpleado empleado(UsuarioActual yo) {
		LocalDate hoy = hora.hoy();
		List<Comprobante> mias = delDia(hoy).stream().filter(c -> yo.id().equals(c.getUsuarioId()))
				.sorted(Comparator.comparing(Comprobante::getFecha).reversed()).toList();
		Panel.Ventas ventas = new Panel.Ventas(suma(mias.stream().map(Comprobante::getTotal).toList()), mias.size(),
				mias.stream().mapToInt(c -> c.getLineas().stream().mapToInt(LineaComprobante::getCantidad).sum()).sum(),
				mias.stream().limit(ULTIMAS_VENTAS).map(ComprobanteResponse::de).toList());
		List<Proceso> listos = procesos.findByEstadoOrderByFechaIngresoAsc(Proceso.LISTO);
		return new Panel.ResumenEmpleado(ventas, vista.procesos(listos, yo), porCobrar(),
				devolucionesDe(devolucionesDelDia(hoy)));
	}

	// ─── Dashboard de Paola u Oscar ───

	/** {@code dia} es el del resumen; si es inválido o futuro, se muestra hoy. */
	@Transactional(readOnly = true)
	public Panel.Dashboard admin(UsuarioActual yo, String dia) {
		Rol rol = yo.rol();
		if (!rol.esAdmin()) {
			throw BusinessException.forbidden();
		}
		Instant ahora = hora.ahora();
		LocalDate hoy = hora.hoy();
		Set<Categoria> mias = categoriasDe(rol);
		List<Producto> todos = productos.findAll();
		Map<UUID, Producto> porId = todos.stream().collect(Collectors.toMap(Producto::getId, Function.identity()));
		Predicate<UUID> esMio = id -> id != null && porId.containsKey(id) && mias.contains(porId.get(id).getCategoria());

		Panel.ResumenDia resumenHoy = resumenDelDia(rol, hoy, porId, esMio);
		Ultimos30 semana = ultimos30(hoy, esMio);
		Panel.ResumenDia resumenAyer = resumenDelDia(rol, hoy.minusDays(1), porId, esMio);
		LocalDate elegido = diaElegido(dia, hoy);
		String tipo = tipoDe(rol);
		List<Proceso> enProceso = procesos.findByTipoAndEstadoNot(tipo, Proceso.ENTREGADO);
		int diaSemana = hoy.getDayOfWeek().getValue() % 7;
		List<Devolucion> devolucionesMias = devolucionesDelDia(hoy).stream()
				.filter(d -> d.getLineas().stream().anyMatch(l -> esMio.test(l.getProductoId()))).toList();

		return new Panel.Dashboard(rol.valor(), new Panel.Dia(resumenHoy.total(), resumenHoy.ventas()),
				new Panel.Dia(resumenAyer.total(), resumenAyer.ventas()),
				new Panel.EnProceso(enProceso.size(),
						(int) enProceso.stream().filter(p -> Proceso.LISTO.equals(p.getEstado())).count()),
				(int) entradas.countByTipoAndLeidaFalseAndDescartadaFechaIsNull(tipo),
				(int) comentarios.countByParaAndEntendidoIsNull(rol.valor()),
				stockBajo(todos, mias),
				proveedores.findByActivoTrue().stream()
						.filter(p -> p.getDiasVisita().contains(diaSemana) && p.getSurte().stream().anyMatch(mias::contains))
						.map(p -> new Panel.ProveedorHoy(p.getId(), p.getNombre(), p.getTelefono())).toList(),
				reclamos.findByAdminAndEstado(rol.valor(), EstadoReclamo.PENDIENTE).size(),
				devolucionesDe(devolucionesMias),
				recordatorios.findByDueno(rol.valor()).stream().filter(r -> ReglasRecordatorio.toca(r, ahora))
						.map(r -> new Panel.RecordatorioHoy(r.getId(), r.getTitulo(), ReglasRecordatorio.proxima(r)))
						.sorted(Comparator.comparing(Panel.RecordatorioHoy::proxima)).toList(),
				elegido.equals(hoy) ? resumenHoy : resumenDelDia(rol, elegido, porId, esMio),
				(int) pedidos.findByAdminOrderByFechaDesc(rol.valor()).stream()
						.filter(p -> p.estado() == EstadoPedido.PENDIENTE || p.estado() == EstadoPedido.PARCIAL).count(),
				(int) enProceso.stream().filter(p -> !Proceso.LISTO.equals(p.getEstado())
						&& p.getFechaIngreso().isBefore(ahora.minus(ATRASADO))).count(),
				rol == Rol.PAOLA ? porCobrar() : null, topDeSiempre(porId, esMio), semana.ventas(),
				semana.sinMovimiento(todos, mias));
	}

	// ─── Ayudas ───

	private static String tipoDe(Rol rol) {
		return rol == Rol.PAOLA ? Entrada.TRAMITE : Entrada.SERVICIO;
	}

	private static Set<Categoria> categoriasDe(Rol rol) {
		Set<Categoria> mias = EnumSet.noneOf(Categoria.class);
		for (Categoria c : Categoria.values()) {
			if (c.dueno() == rol) {
				mias.add(c);
			}
		}
		return mias;
	}

	private static LocalDate diaElegido(String dia, LocalDate hoy) {
		if (dia == null || dia.isBlank()) {
			return hoy;
		}
		try {
			LocalDate d = LocalDate.parse(dia);
			return d.isAfter(hoy) ? hoy : d;
		} catch (DateTimeParseException e) {
			return hoy;
		}
	}

	private static BigDecimal suma(List<BigDecimal> montos) {
		return Dinero.redondear(montos.stream().reduce(BigDecimal.ZERO, BigDecimal::add));
	}

	private List<Comprobante> delDia(LocalDate dia) {
		return comprobantes.entre(HoraGuatemala.inicioDelDia(dia), HoraGuatemala.inicioDelDia(dia.plusDays(1)));
	}

	private List<Devolucion> devolucionesDelDia(LocalDate dia) {
		Instant hasta = HoraGuatemala.inicioDelDia(dia.plusDays(1));
		return devoluciones.findByFechaGreaterThanEqualOrderByFechaDesc(HoraGuatemala.inicioDelDia(dia)).stream()
				.filter(d -> d.getFecha().isBefore(hasta)).toList();
	}

	private static Panel.Devoluciones devolucionesDe(List<Devolucion> lista) {
		return new Panel.Devoluciones(lista.size(), suma(lista.stream().map(Devolucion::getSaldo).toList()));
	}

	private Panel.PorCobrar porCobrar() {
		ResumenPendientes r = pendientes.resumen();
		return new Panel.PorCobrar(r.porCobrar(), r.cuentasConSaldo());
	}

	private static List<Panel.StockBajo> stockBajo(List<Producto> todos, Set<Categoria> mias) {
		return todos.stream().filter(p -> p.isActivo() && mias.contains(p.getCategoria()))
				.filter(p -> p.nivel() == NivelStock.CRITICO)
				.sorted(Comparator.comparingInt(Producto::unidadesALaVenta))
				.map(p -> new Panel.StockBajo(p.getId(), p.getNombre(), p.getCodigo(), p.unidadesALaVenta(), p.nivel(),
						AvisosStock.deBodega(p)
								? new Panel.Bodega(p.getStockPaquetes(), Textos.plural(p.nombreDelPaquete()).toLowerCase())
								: null))
				.toList();
	}

	private static BigDecimal cobrado(LineaComprobante l) {
		return l.getDescuento() == null ? l.getSubtotal() : l.getSubtotal().subtract(l.getDescuento());
	}

	/** Resumen de un día (sección 15.6): solo las líneas de productos de quien lo ve. */
	private Panel.ResumenDia resumenDelDia(Rol rol, LocalDate dia, Map<UUID, Producto> porId, Predicate<UUID> esMio) {
		BigDecimal total = BigDecimal.ZERO;
		int ventas = 0;
		int unidades = 0;
		Map<UUID, Panel.VentaEmpleado> empleados = new LinkedHashMap<>();
		Map<UUID, Panel.ProductoDia> vendidos = new LinkedHashMap<>();
		for (Comprobante v : delDia(dia)) {
			BigDecimal deEsta = BigDecimal.ZERO;
			for (LineaComprobante l : v.getLineas()) {
				if (!esMio.test(l.getProductoId())) {
					continue;
				}
				Producto p = porId.get(l.getProductoId());
				BigDecimal cobrado = cobrado(l);
				deEsta = deEsta.add(cobrado);
				int u = l.getPresentacion() == Presentacion.PAQUETE && p.esFraccionable()
						? l.getCantidad() * p.getUnidadesPorPaquete()
						: l.getCantidad();
				unidades += u;
				Panel.ProductoDia antes = vendidos.getOrDefault(p.getId(), new Panel.ProductoDia(p.getNombre(), 0, BigDecimal.ZERO));
				vendidos.put(p.getId(), new Panel.ProductoDia(p.getNombre(), antes.cantidad() + u,
						Dinero.redondear(antes.total().add(cobrado))));
			}
			if (deEsta.signum() == 0) {
				continue;
			}
			ventas++;
			total = total.add(deEsta);
			Panel.VentaEmpleado e = empleados.getOrDefault(v.getUsuarioId(),
					new Panel.VentaEmpleado(v.getAtendio(), BigDecimal.ZERO, 0));
			empleados.put(v.getUsuarioId(),
					new Panel.VentaEmpleado(e.nombre(), Dinero.redondear(e.total().add(deEsta)), e.ventas() + 1));
		}
		List<UUID> suyos = porId.keySet().stream().filter(esMio).toList();
		Instant desde = HoraGuatemala.inicioDelDia(dia);
		Instant hasta = HoraGuatemala.inicioDelDia(dia.plusDays(1));
		return new Panel.ResumenDia(dia.toString(), Dinero.redondear(total), ventas, unidades,
				empleados.values().stream().sorted(Comparator.comparing(Panel.VentaEmpleado::total).reversed()).toList(),
				vendidos.values().stream().sorted(Comparator.comparingInt(Panel.ProductoDia::cantidad).reversed())
						.limit(TOP_PRODUCTOS).toList(),
				movimientosDe(TipoMovimiento.CONSUMO_INTERNO, desde, hasta, suyos, porId),
				movimientosDe(TipoMovimiento.MERMA, desde, hasta, suyos, porId),
				(int) entradas.countByTipoAndFechaGreaterThanEqualAndFechaLessThan(tipoDe(rol), desde, hasta),
				entregadosDe(rol, desde, hasta));
	}

	/** Lo que se entregó ese día: Paola sus trámites, Oscar sus servicios técnicos. */
	private List<Panel.Entregado> entregadosDe(Rol rol, Instant desde, Instant hasta) {
		return procesos.findByEntregaFechaGreaterThanEqualAndEntregaFechaLessThan(desde, hasta).stream()
				.filter(p -> p.getResponsable().equals(rol.valor()))
				.sorted(Comparator.comparing(Proceso::getEntregaFecha))
				.map(p -> new Panel.Entregado(p.getId(), p.getClienteNombre(), nombreDe(p),
						p.getCobroTotal() == null ? BigDecimal.ZERO : p.cobradoAlEntregar(), p.getEntregadoPor(),
						p.getEntregaFecha(), p.getFiado().signum() > 0 ? p.getFiado() : null))
				.toList();
	}

	private static String nombreDe(Proceso p) {
		if (p.esTramite()) {
			return p.getTramiteNombre() == null ? "Trámite" : p.getTramiteNombre();
		}
		String equipo = Textos.limpiar((p.getEquipo() == null ? "" : p.getEquipo()) + " "
				+ (p.getMarcaModelo() == null ? "" : p.getMarcaModelo()));
		return equipo.isBlank() ? "Servicio técnico" : equipo;
	}

	/** Los 10 productos (suyos) más vendidos desde que se usa el sistema, por unidades. */
	private List<Panel.TopProducto> topDeSiempre(Map<UUID, Producto> porId, Predicate<UUID> esMio) {
		Map<UUID, Panel.TopProducto> top = new LinkedHashMap<>();
		for (Object[] fila : comprobantes.vendidoPorProducto()) {
			UUID id = (UUID) fila[0];
			if (!esMio.test(id)) {
				continue;
			}
			Producto p = porId.get(id);
			int cantidad = ((Number) fila[2]).intValue();
			int u = fila[1] == Presentacion.PAQUETE && p.esFraccionable() ? cantidad * p.getUnidadesPorPaquete() : cantidad;
			BigDecimal cobrado = fila[3] == null ? BigDecimal.ZERO : new BigDecimal(fila[3].toString());
			Panel.TopProducto antes = top.getOrDefault(id, new Panel.TopProducto(p.getNombre(), 0, BigDecimal.ZERO));
			top.put(id, new Panel.TopProducto(p.getNombre(), antes.cantidad() + u,
					Dinero.redondear(antes.total().add(cobrado))));
		}
		return top.values().stream().sorted(Comparator.comparingInt(Panel.TopProducto::cantidad).reversed()
				.thenComparing(Panel.TopProducto::total, Comparator.reverseOrder())).limit(10).toList();
	}

	/** Ventas (líneas propias) de los últimos 7 días y qué productos se vendieron en los últimos 30. */
	private record Ultimos30(List<Panel.VentaDia> ventas, Set<UUID> vendidos) {

		Panel.SinMovimiento sinMovimiento(List<Producto> todos, Set<Categoria> mias) {
			List<Producto> quietos = todos.stream()
					.filter(p -> p.isActivo() && mias.contains(p.getCategoria()) && !vendidos.contains(p.getId()))
					.sorted(Comparator.comparingInt(Producto::unidadesALaVenta).reversed()
							.thenComparing(Producto::getNombre))
					.toList();
			return new Panel.SinMovimiento(quietos.size(), quietos.stream().limit(SIN_MOVIMIENTO)
					.map(p -> new Panel.ProductoQuieto(p.getId(), p.getNombre(), p.getCodigo(), p.unidadesALaVenta()))
					.toList());
		}
	}

	private Ultimos30 ultimos30(LocalDate hoy, Predicate<UUID> esMio) {
		LocalDate desde = hoy.minusDays(DIAS_QUIETO - 1L);
		LocalDate semana = hoy.minusDays(DIAS_SEMANA - 1L);
		Map<LocalDate, BigDecimal> porDia = new TreeMap<>();
		for (LocalDate d = semana; !d.isAfter(hoy); d = d.plusDays(1)) {
			porDia.put(d, BigDecimal.ZERO);
		}
		Set<UUID> vendidos = new HashSet<>();
		for (Comprobante v : comprobantes.entre(HoraGuatemala.inicioDelDia(desde),
				HoraGuatemala.inicioDelDia(hoy.plusDays(1)))) {
			LocalDate dia = HoraGuatemala.diaDe(v.getFecha());
			for (LineaComprobante l : v.getLineas()) {
				if (esMio.test(l.getProductoId())) {
					vendidos.add(l.getProductoId());
					porDia.computeIfPresent(dia, (k, t) -> t.add(cobrado(l)));
				}
			}
		}
		return new Ultimos30(porDia.entrySet().stream()
				.map(e -> new Panel.VentaDia(e.getKey().toString(), Dinero.redondear(e.getValue()))).toList(), vendidos);
	}

	private List<Panel.Movimiento> movimientosDe(TipoMovimiento tipo, Instant desde, Instant hasta, List<UUID> suyos,
			Map<UUID, Producto> porId) {
		if (suyos.isEmpty()) {
			return List.of();
		}
		List<Panel.Movimiento> lista = new ArrayList<>();
		for (MovimientoInventario m : movimientos.delTipoEntre(tipo, desde, hasta, suyos)) {
			lista.add(new Panel.Movimiento(porId.get(m.getProductoId()).getNombre(), Math.abs(m.getCantidad()),
					m.getDetalle(), m.getRegistradoPor()));
		}
		return lista;
	}
}
