package gt.pccoca.backend.caja.service;

import gt.pccoca.backend.caja.dto.Caja;
import gt.pccoca.backend.caja.dto.CuadreRequest;
import gt.pccoca.backend.caja.dto.ExternoRequest;
import gt.pccoca.backend.catalogos.entity.Tramite;
import gt.pccoca.backend.catalogos.repository.TramiteRepository;
import gt.pccoca.backend.devoluciones.entity.Devolucion;
import gt.pccoca.backend.devoluciones.repository.DevolucionRepository;
import gt.pccoca.backend.pendientes.entity.PagoCuenta;
import gt.pccoca.backend.pendientes.repository.PagoCuentaRepository;
import gt.pccoca.backend.procesos.entity.Entrada;
import gt.pccoca.backend.procesos.entity.Proceso;
import gt.pccoca.backend.procesos.repository.EntradaRepository;
import gt.pccoca.backend.procesos.repository.ProcesoRepository;
import gt.pccoca.backend.productos.entity.Producto;
import gt.pccoca.backend.productos.repository.ProductoRepository;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.money.Dinero;
import gt.pccoca.backend.shared.security.Rol;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import gt.pccoca.backend.ventas.entity.Comprobante;
import gt.pccoca.backend.ventas.entity.LineaComprobante;
import gt.pccoca.backend.ventas.repository.ComprobanteRepository;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cuadre de caja (solo Paola). El empleado no registra nada extra: al final del día el sistema
 * suma lo que se registró (ventas, trámites y servicios cobrados, abonos de Pendientes y lo que
 * pagaron de más en devoluciones), Paola cuenta el efectivo y anota lo que entró por fuera
 * (impresiones, copias…) y lo que entró por transferencia.
 */
@Service
public class CajaService {

	private static final int DIAS_ATRAS = 400;
	private static final BigDecimal MAXIMO = new BigDecimal("1000000");

	private final ComprobanteRepository comprobantes;
	private final DevolucionRepository devoluciones;
	private final EntradaRepository entradas;
	private final ProcesoRepository procesos;
	private final PagoCuentaRepository pagos;
	private final ProductoRepository productos;
	private final TramiteRepository tramites;
	private final JdbcTemplate jdbc;
	private final HoraGuatemala hora;

	public CajaService(ComprobanteRepository comprobantes, DevolucionRepository devoluciones, EntradaRepository entradas,
			ProcesoRepository procesos, PagoCuentaRepository pagos, ProductoRepository productos,
			TramiteRepository tramites, JdbcTemplate jdbc, HoraGuatemala hora) {
		this.comprobantes = comprobantes;
		this.devoluciones = devoluciones;
		this.entradas = entradas;
		this.procesos = procesos;
		this.pagos = pagos;
		this.productos = productos;
		this.tramites = tramites;
		this.jdbc = jdbc;
		this.hora = hora;
	}

	// ─── Qué movió el dinero ───

	enum Tipo {
		VENTAS_PAOLA, VENTAS_OSCAR, TRAMITES, SERVICIOS, ABONOS, DEVOLUCIONES
	}

	/** Un ingreso registrado en el sistema: qué día, quién lo cobró, de qué y cuánto. */
	record Movimiento(LocalDate dia, String empleado, Tipo tipo, BigDecimal monto) {
	}

	private record Externo(UUID id, LocalDate dia, String concepto, BigDecimal monto, String registradoPor) {
	}

	private record Salida(LocalDate dia, String concepto, BigDecimal monto, String registradoPor) {
	}

	private record Guardado(LocalDate dia, BigDecimal fondo, BigDecimal contado, BigDecimal transferencias,
			BigDecimal esperado, BigDecimal diferencia, String nota, String por, Instant fecha) {
	}

	/** Todo lo de un rango de días, cargado una sola vez. */
	private record Rango(List<Movimiento> movimientos, List<Externo> externos, List<Salida> salidas,
			Map<LocalDate, Guardado> cuadres) {
	}

	private Rango cargar(LocalDate desde, LocalDate hasta) {
		Instant inicio = HoraGuatemala.inicioDelDia(desde);
		Instant fin = HoraGuatemala.inicioDelDia(hasta.plusDays(1));
		List<Movimiento> movs = new ArrayList<>();
		ventas(inicio, fin, movs);
		for (Devolucion d : devoluciones.findByFechaGreaterThanEqualOrderByFechaDesc(inicio)) {
			if (d.getFecha().isBefore(fin) && d.getDiferencia() != null && d.getDiferencia().signum() > 0) {
				movs.add(new Movimiento(HoraGuatemala.diaDe(d.getFecha()), d.getAtendio(), Tipo.DEVOLUCIONES,
						d.getDiferencia()));
			}
		}
		tramitesYServicios(inicio, fin, movs);
		for (PagoCuenta p : pagos.findByFechaGreaterThanEqualAndFechaLessThan(inicio, fin)) {
			movs.add(new Movimiento(HoraGuatemala.diaDe(p.getFecha()), p.getRegistradoPor(), Tipo.ABONOS, p.getMonto()));
		}
		List<Externo> externos = jdbc.query(
				"SELECT id, dia, concepto, monto, registrado_por FROM movimiento_externo WHERE dia BETWEEN ? AND ? ORDER BY created_at",
				(rs, n) -> new Externo(rs.getObject("id", UUID.class), rs.getDate("dia").toLocalDate(),
						rs.getString("concepto"), rs.getBigDecimal("monto"), rs.getString("registrado_por")),
				Date.valueOf(desde), Date.valueOf(hasta));
		List<Salida> salidas = jdbc.query("""
				SELECT a.dia, g.nombre, a.monto, a.registrado_por FROM gasto_adelanto a JOIN gasto g ON g.id = a.gasto_id
				WHERE a.de_caja AND a.dia BETWEEN ? AND ? ORDER BY a.created_at
				""", (rs, n) -> new Salida(rs.getDate("dia").toLocalDate(), "Adelanto: " + rs.getString("nombre"),
				rs.getBigDecimal("monto"), rs.getString("registrado_por")), Date.valueOf(desde), Date.valueOf(hasta));
		Map<LocalDate, Guardado> cuadres = new HashMap<>();
		jdbc.query("SELECT * FROM cuadre_caja WHERE dia BETWEEN ? AND ?", rs -> {
			LocalDate dia = rs.getDate("dia").toLocalDate();
			BigDecimal esperado = rs.getBigDecimal("fondo").add(rs.getBigDecimal("sistema"))
					.add(rs.getBigDecimal("externos")).subtract(rs.getBigDecimal("salidas"))
					.subtract(rs.getBigDecimal("transferencias"));
			cuadres.put(dia, new Guardado(dia, rs.getBigDecimal("fondo"), rs.getBigDecimal("contado"),
					rs.getBigDecimal("transferencias"), esperado, rs.getBigDecimal("diferencia"), rs.getString("nota"),
					rs.getString("cuadrado_por"), rs.getTimestamp("fecha").toInstant()));
		}, Date.valueOf(desde), Date.valueOf(hasta));
		return new Rango(movs, externos, salidas, cuadres);
	}

	/** Cada venta se reparte entre Paola y Oscar según de quién es cada producto. */
	private void ventas(Instant inicio, Instant fin, List<Movimiento> movs) {
		Map<UUID, Producto> porId = productos.findAll().stream()
				.collect(Collectors.toMap(Producto::getId, Function.identity()));
		for (Comprobante v : comprobantes.entre(inicio, fin)) {
			BigDecimal paola = BigDecimal.ZERO;
			BigDecimal oscar = BigDecimal.ZERO;
			for (LineaComprobante l : v.getLineas()) {
				BigDecimal cobrado = l.getDescuento() == null ? l.getSubtotal() : l.getSubtotal().subtract(l.getDescuento());
				Producto p = l.getProductoId() == null ? null : porId.get(l.getProductoId());
				if (p != null && p.getCategoria().dueno() == Rol.OSCAR) {
					oscar = oscar.add(cobrado);
				} else {
					paola = paola.add(cobrado);
				}
			}
			LocalDate dia = HoraGuatemala.diaDe(v.getFecha());
			if (paola.signum() != 0) {
				movs.add(new Movimiento(dia, v.getAtendio(), Tipo.VENTAS_PAOLA, paola));
			}
			if (oscar.signum() != 0) {
				movs.add(new Movimiento(dia, v.getAtendio(), Tipo.VENTAS_OSCAR, oscar));
			}
		}
	}

	/**
	 * Trámites: lo que el cliente dejó al recibirlo (anticipo, o todo si pagó "Cancelado" y el precio
	 * es fijo) cuenta ese día; el resto, el día que se entrega. Servicios: al entregar.
	 */
	private void tramitesYServicios(Instant inicio, Instant fin, List<Movimiento> movs) {
		List<Entrada> recibidas = entradas.findByTipoAndDescartadaFechaIsNullAndFechaGreaterThanEqualAndFechaLessThan(
				Entrada.TRAMITE, inicio, fin);
		List<Proceso> entregados = procesos.findByEntregaFechaGreaterThanEqualAndEntregaFechaLessThan(inicio, fin);
		Set<UUID> ids = new TreeSet<>();
		recibidas.stream().map(Entrada::getTramiteId).filter(Objects::nonNull).forEach(ids::add);
		entregados.stream().map(Proceso::getTramiteId).filter(Objects::nonNull).forEach(ids::add);
		Map<UUID, BigDecimal> precioFijo = new HashMap<>();
		for (Tramite t : tramites.findAllById(ids)) {
			if (t.getPrecio() != null && t.getPrecio().getMonto() != null && t.getPrecio().getMontoMax() == null) {
				precioFijo.put(t.getId(), t.getPrecio().getMonto());
			}
		}
		for (Entrada e : recibidas) {
			BigDecimal dejo = alRecibir(e.getPagoEstado(), e.getPagoAnticipo(), precioFijo.get(e.getTramiteId()));
			if (dejo.signum() > 0) {
				movs.add(new Movimiento(HoraGuatemala.diaDe(e.getFecha()), e.getEnviadaPor(), Tipo.TRAMITES, dejo));
			}
		}
		for (Proceso p : entregados) {
			if (p.getCobroTotal() == null) {
				continue;
			}
			LocalDate dia = HoraGuatemala.diaDe(p.getEntregaFecha());
			if (p.esTramite()) {
				BigDecimal dejo = alRecibir(p.getPagoEstado(), p.getPagoAnticipo(), precioFijo.get(p.getTramiteId()));
				BigDecimal resto = p.getCobroTotal().subtract(dejo);
				if (resto.signum() > 0) {
					movs.add(new Movimiento(dia, p.getEntregadoPor(), Tipo.TRAMITES, resto));
				}
			} else {
				movs.add(new Movimiento(dia, p.getEntregadoPor(), Tipo.SERVICIOS, p.getCobroTotal()));
			}
		}
	}

	static BigDecimal alRecibir(String estado, BigDecimal anticipo, BigDecimal precioFijo) {
		if ("anticipo".equals(estado) && anticipo != null) {
			return anticipo;
		}
		if ("cancelado".equals(estado) && precioFijo != null) {
			return precioFijo;
		}
		return BigDecimal.ZERO;
	}

	// ─── Armar el día y el mes ───

	private static BigDecimal suma(List<BigDecimal> montos) {
		return Dinero.redondear(montos.stream().reduce(BigDecimal.ZERO, BigDecimal::add));
	}

	private static BigDecimal deTipo(List<Movimiento> movs, Tipo tipo) {
		return suma(movs.stream().filter(m -> m.tipo() == tipo).map(Movimiento::monto).toList());
	}

	private static Caja.Sistema sistema(List<Movimiento> movs) {
		return new Caja.Sistema(deTipo(movs, Tipo.VENTAS_PAOLA), deTipo(movs, Tipo.VENTAS_OSCAR),
				deTipo(movs, Tipo.TRAMITES), deTipo(movs, Tipo.SERVICIOS), deTipo(movs, Tipo.ABONOS),
				deTipo(movs, Tipo.DEVOLUCIONES), suma(movs.stream().map(Movimiento::monto).toList()));
	}

	private static List<Caja.Empleado> porEmpleado(List<Movimiento> movs) {
		Map<String, List<Movimiento>> de = movs.stream()
				.collect(Collectors.groupingBy(m -> m.empleado() == null ? "Sin nombre" : m.empleado(),
						LinkedHashMap::new, Collectors.toList()));
		return de.entrySet().stream().map(e -> {
			List<Movimiento> suyos = e.getValue();
			BigDecimal ventas = deTipo(suyos, Tipo.VENTAS_PAOLA).add(deTipo(suyos, Tipo.VENTAS_OSCAR));
			BigDecimal tramites = deTipo(suyos, Tipo.TRAMITES).add(deTipo(suyos, Tipo.SERVICIOS));
			return new Caja.Empleado(e.getKey(), ventas, tramites, deTipo(suyos, Tipo.ABONOS),
					deTipo(suyos, Tipo.DEVOLUCIONES), suma(suyos.stream().map(Movimiento::monto).toList()));
		}).sorted(Comparator.comparing(Caja.Empleado::total).reversed()).toList();
	}

	private Caja.Dia armarDia(LocalDate dia, Rango r) {
		List<Movimiento> movs = r.movimientos().stream().filter(m -> m.dia().equals(dia)).toList();
		List<Caja.Externo> externos = r.externos().stream().filter(x -> x.dia().equals(dia))
				.map(x -> new Caja.Externo(x.id(), x.concepto(), x.monto(), x.registradoPor())).toList();
		List<Caja.Salida> salidas = r.salidas().stream().filter(s -> s.dia().equals(dia))
				.map(s -> new Caja.Salida(s.concepto(), s.monto(), s.registradoPor())).toList();
		Guardado g = r.cuadres().get(dia);
		Caja.Cuadre cuadre = g == null ? null
				: new Caja.Cuadre(g.fondo(), g.contado(), g.transferencias(), g.esperado(), g.diferencia(), g.nota(),
						g.por(), g.fecha());
		return new Caja.Dia(dia.toString(), sistema(movs), porEmpleado(movs), externos,
				suma(externos.stream().map(Caja.Externo::monto).toList()), salidas,
				suma(salidas.stream().map(Caja.Salida::monto).toList()), fondoSugerido(dia), cuadre);
	}

	/** El sencillo del último cuadre (si no hay, cero). */
	private BigDecimal fondoSugerido(LocalDate dia) {
		List<BigDecimal> f = jdbc.queryForList("SELECT fondo FROM cuadre_caja WHERE dia <= ? ORDER BY dia DESC LIMIT 1",
				BigDecimal.class, Date.valueOf(dia));
		return f.isEmpty() ? BigDecimal.ZERO : f.get(0);
	}

	/** El cuadre de un día (hoy o de días anteriores). */
	@Transactional(readOnly = true)
	public Caja.Dia dia(UsuarioActual yo, String dia) {
		LocalDate d = diaValido(yo, dia);
		return armarDia(d, cargar(d, d));
	}

	/** Resumen del mes: cada día con movimientos o cuadre, totales y diferencias. */
	@Transactional(readOnly = true)
	public Caja.Mes mes(UsuarioActual yo, String mes) {
		soloPaola(yo);
		YearMonth m;
		try {
			m = YearMonth.parse(mes == null ? "" : mes);
		} catch (DateTimeParseException e) {
			throw invalido("Mes no válido");
		}
		LocalDate hoy = hora.hoy();
		if (m.isAfter(YearMonth.from(hoy))) {
			throw BusinessException.conflict("MES_FUTURO", "Ese mes todavía no llega");
		}
		LocalDate desde = m.atDay(1);
		LocalDate hasta = m.atEndOfMonth().isAfter(hoy) ? hoy : m.atEndOfMonth();
		Rango r = cargar(desde, hasta);
		Set<LocalDate> dias = new TreeSet<>();
		r.movimientos().forEach(x -> dias.add(x.dia()));
		r.externos().forEach(x -> dias.add(x.dia()));
		r.salidas().forEach(x -> dias.add(x.dia()));
		dias.addAll(r.cuadres().keySet());
		Map<LocalDate, Caja.ResumenDia> lista = new TreeMap<>();
		for (LocalDate d : dias) {
			BigDecimal sistema = suma(r.movimientos().stream().filter(x -> x.dia().equals(d)).map(Movimiento::monto).toList());
			BigDecimal externos = suma(r.externos().stream().filter(x -> x.dia().equals(d)).map(Externo::monto).toList());
			BigDecimal salidas = suma(r.salidas().stream().filter(x -> x.dia().equals(d)).map(Salida::monto).toList());
			Guardado g = r.cuadres().get(d);
			lista.put(d, new Caja.ResumenDia(d.toString(), sistema, externos, salidas, g == null ? null : g.contado(),
					g == null ? null : g.diferencia(), g != null));
		}
		Caja.Sistema s = sistema(r.movimientos());
		BigDecimal externos = suma(r.externos().stream().map(Externo::monto).toList());
		BigDecimal salidas = suma(r.salidas().stream().map(Salida::monto).toList());
		List<BigDecimal> diferencias = r.cuadres().values().stream().map(Guardado::diferencia).toList();
		return new Caja.Mes(m.toString(), new ArrayList<>(lista.values()),
				new Caja.Totales(s.ventasPaola(), s.ventasOscar(), s.tramites(), s.servicios(), s.abonos(),
						s.devoluciones(), externos, salidas, Dinero.redondear(s.total().add(externos).subtract(salidas))),
				suma(diferencias.stream().filter(x -> x.signum() > 0).toList()),
				suma(diferencias.stream().filter(x -> x.signum() < 0).map(BigDecimal::negate).toList()),
				(int) lista.values().stream().filter(x -> !x.cuadrado()).count(), porEmpleado(r.movimientos()));
	}

	// ─── Lo que anota Paola ───

	@Transactional
	public Caja.Dia agregarExterno(UsuarioActual yo, String dia, ExternoRequest d) {
		LocalDate fecha = diaValido(yo, dia);
		String concepto = d == null || d.concepto() == null ? "" : d.concepto().strip();
		if (concepto.length() < 2) {
			throw invalido("Escribe de qué fue (ej. Impresiones)");
		}
		if (concepto.length() > 80) {
			throw invalido("Máximo 80 caracteres");
		}
		BigDecimal monto = monto(d.monto(), false);
		jdbc.update("INSERT INTO movimiento_externo (dia, concepto, monto, registrado_por) VALUES (?, ?, ?, ?)",
				Date.valueOf(fecha), concepto, monto, yo.nombre());
		return armarDia(fecha, cargar(fecha, fecha));
	}

	@Transactional
	public Caja.Dia quitarExterno(UsuarioActual yo, String dia, UUID id) {
		LocalDate fecha = diaValido(yo, dia);
		if (jdbc.update("DELETE FROM movimiento_externo WHERE id = ? AND dia = ?", id, Date.valueOf(fecha)) == 0) {
			throw BusinessException.notFound("Ese movimiento ya no existe");
		}
		return armarDia(fecha, cargar(fecha, fecha));
	}

	/** Guarda (o corrige) el cuadre del día con lo que hay en este momento. */
	@Transactional
	public Caja.Dia cuadrar(UsuarioActual yo, String dia, CuadreRequest d) {
		LocalDate fecha = diaValido(yo, dia);
		if (d == null) {
			throw invalido("Escribe cuánto efectivo hay");
		}
		BigDecimal fondo = d.fondo() == null ? BigDecimal.ZERO : monto(d.fondo(), true);
		if (d.contado() == null) {
			throw invalido("Escribe cuánto efectivo hay");
		}
		BigDecimal contado = monto(d.contado(), true);
		BigDecimal transferencias = d.transferencias() == null ? BigDecimal.ZERO : monto(d.transferencias(), true);
		String nota = d.nota() == null || d.nota().isBlank() ? null : d.nota().strip();
		if (nota != null && nota.length() > 300) {
			throw invalido("Máximo 300 caracteres");
		}
		Caja.Dia actual = armarDia(fecha, cargar(fecha, fecha));
		BigDecimal esperado = fondo.add(actual.sistema().total()).add(actual.totalExternos())
				.subtract(actual.totalSalidas()).subtract(transferencias);
		BigDecimal diferencia = Dinero.redondear(contado.subtract(esperado));
		jdbc.update("""
				INSERT INTO cuadre_caja (dia, fondo, contado, transferencias, sistema, externos, salidas, diferencia, nota,
				  cuadrado_por, fecha)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
				ON CONFLICT (dia) DO UPDATE SET fondo = EXCLUDED.fondo, contado = EXCLUDED.contado,
				  transferencias = EXCLUDED.transferencias, sistema = EXCLUDED.sistema, externos = EXCLUDED.externos,
				  salidas = EXCLUDED.salidas, diferencia = EXCLUDED.diferencia, nota = EXCLUDED.nota,
				  cuadrado_por = EXCLUDED.cuadrado_por, fecha = EXCLUDED.fecha
				""", Date.valueOf(fecha), fondo, contado, transferencias, actual.sistema().total(), actual.totalExternos(),
				actual.totalSalidas(), diferencia, nota, yo.nombre(), Timestamp.from(hora.ahora()));
		return armarDia(fecha, cargar(fecha, fecha));
	}

	/** Lo externo de un mes (para el reporte mensual de Paola). */
	@Transactional(readOnly = true)
	public BigDecimal externosDelMes(YearMonth mes) {
		BigDecimal total = jdbc.queryForObject(
				"SELECT COALESCE(SUM(monto), 0) FROM movimiento_externo WHERE dia BETWEEN ? AND ?", BigDecimal.class,
				Date.valueOf(mes.atDay(1)), Date.valueOf(mes.atEndOfMonth()));
		return Dinero.redondear(total == null ? BigDecimal.ZERO : total);
	}

	// ─── Ayudas ───

	private static BusinessException invalido(String mensaje) {
		return BusinessException.badRequest("DATOS_INVALIDOS", mensaje);
	}

	private static void soloPaola(UsuarioActual yo) {
		if (yo.rol() != Rol.PAOLA) {
			throw BusinessException.forbidden();
		}
	}

	private LocalDate diaValido(UsuarioActual yo, String dia) {
		soloPaola(yo);
		LocalDate d;
		try {
			d = LocalDate.parse(dia == null ? "" : dia);
		} catch (DateTimeParseException e) {
			throw invalido("Fecha no válida");
		}
		LocalDate hoy = hora.hoy();
		if (d.isAfter(hoy)) {
			throw BusinessException.conflict("DIA_FUTURO", "Ese día todavía no llega");
		}
		if (d.isBefore(hoy.minusDays(DIAS_ATRAS))) {
			throw BusinessException.conflict("DIA_VIEJO", "Solo se puede ver hasta un año atrás");
		}
		return d;
	}

	private static BigDecimal monto(BigDecimal monto, boolean ceroPermitido) {
		if (monto == null) {
			throw invalido("Escribe el monto");
		}
		if (monto.signum() < 0 || (!ceroPermitido && monto.signum() == 0)) {
			throw invalido(ceroPermitido ? "El monto no puede ser negativo" : "El monto debe ser mayor que cero");
		}
		if (monto.compareTo(MAXIMO) > 0) {
			throw invalido("Revisa el monto");
		}
		if (monto.stripTrailingZeros().scale() > 2) {
			throw invalido("Máximo 2 decimales");
		}
		return monto;
	}
}
