package gt.pccoca.backend.reportes.service;

import gt.pccoca.backend.reportes.dto.AdelantoRequest;
import gt.pccoca.backend.reportes.dto.GastoRequest;
import gt.pccoca.backend.reportes.dto.Reporte;
import gt.pccoca.backend.reportes.entity.Gasto;
import gt.pccoca.backend.reportes.repository.GastoRepository;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.money.Dinero;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gastos del mes de Paola u Oscar. Mientras un mes no se toca, muestra los fijos del último mes
 * anotado (mismo monto); al primer cambio el mes queda anotado con esa lista y ya se edita aparte.
 */
@Service
public class GastoService {

	/** Los que vienen en la lista la primera vez (sección 15.2). */
	static final List<Reporte.GastoItem> FIJOS = List.of(
			Reporte.GastoItem.sinAdelantos("fijo-agua", "Agua", BigDecimal.ZERO, true),
			Reporte.GastoItem.sinAdelantos("fijo-luz", "Luz", BigDecimal.ZERO, true),
			Reporte.GastoItem.sinAdelantos("fijo-internet", "Internet", BigDecimal.ZERO, true),
			Reporte.GastoItem.sinAdelantos("fijo-alquiler", "Alquiler", BigDecimal.ZERO, true));
	private static final Pattern MES = Pattern.compile("^20\\d{2}-(?:0[1-9]|1[0-2])$");
	private static final int MAX_GASTOS = 40;
	private static final BigDecimal MAXIMO = new BigDecimal("1000000");

	private final GastoRepository gastos;
	private final JdbcTemplate jdbc;
	private final HoraGuatemala hora;

	public GastoService(GastoRepository gastos, JdbcTemplate jdbc, HoraGuatemala hora) {
		this.gastos = gastos;
		this.jdbc = jdbc;
		this.hora = hora;
	}

	private static BusinessException invalido(String mensaje) {
		return BusinessException.badRequest("DATOS_INVALIDOS", mensaje);
	}

	/** Paola u Oscar: cada quien sus gastos. */
	static String dueno(UsuarioActual yo) {
		if (!yo.rol().esAdmin()) {
			throw BusinessException.forbidden();
		}
		return yo.rol().valor();
	}

	/** "2026-11", que no sea de un mes que todavía no llega. */
	YearMonth mes(String mes) {
		if (mes == null || !MES.matcher(mes).matches()) {
			throw invalido("Mes no válido");
		}
		YearMonth m = YearMonth.parse(mes);
		if (m.isAfter(YearMonth.from(hora.hoy()))) {
			throw BusinessException.conflict("MES_FUTURO", "Ese mes todavía no llega");
		}
		return m;
	}

	private boolean anotado(String dueno, String mes) {
		Integer n = jdbc.queryForObject("SELECT count(*) FROM gasto_mes WHERE dueno = ? AND mes = ?", Integer.class,
				dueno, mes);
		return n != null && n > 0;
	}

	private static Reporte.GastoItem item(Gasto g) {
		return Reporte.GastoItem.sinAdelantos(g.getId().toString(), g.getNombre(), g.getMonto(), g.isFijo());
	}

	private Map<UUID, List<Reporte.Adelanto>> adelantosDe(String dueno, String mes) {
		Map<UUID, List<Reporte.Adelanto>> de = new HashMap<>();
		jdbc.query("""
				SELECT a.id, a.gasto_id, a.dia, a.monto, a.de_caja, a.registrado_por
				FROM gasto_adelanto a JOIN gasto g ON g.id = a.gasto_id
				WHERE g.dueno = ? AND g.mes = ? ORDER BY a.dia, a.created_at
				""", rs -> {
					de.computeIfAbsent(rs.getObject("gasto_id", UUID.class), k -> new ArrayList<>())
							.add(new Reporte.Adelanto(rs.getObject("id", UUID.class), rs.getDate("dia").toLocalDate().toString(),
									rs.getBigDecimal("monto"), rs.getBoolean("de_caja"), rs.getString("registrado_por")));
				}, dueno, mes);
		return de;
	}

	private static Reporte.GastoItem conAdelantos(Gasto g, List<Reporte.Adelanto> adelantos) {
		BigDecimal adelantado = Dinero.redondear(
				adelantos.stream().map(Reporte.Adelanto::monto).reduce(BigDecimal.ZERO, BigDecimal::add));
		return new Reporte.GastoItem(g.getId().toString(), g.getNombre(), g.getMonto(), g.isFijo(), adelantos,
				adelantado, Dinero.redondear(g.getMonto().subtract(adelantado)));
	}

	/** Los gastos que salen en el reporte de ese mes. */
	@Transactional(readOnly = true)
	public List<Reporte.GastoItem> delMes(String dueno, String mes) {
		if (anotado(dueno, mes)) {
			List<Gasto> lista = gastos.findByDuenoAndMesOrderByPosicionAsc(dueno, mes);
			Map<UUID, List<Reporte.Adelanto>> adelantos = adelantosDe(dueno, mes);
			return lista.stream().map(g -> conAdelantos(g, adelantos.getOrDefault(g.getId(), List.of()))).toList();
		}
		List<String> anteriores = jdbc.queryForList(
				"SELECT mes FROM gasto_mes WHERE dueno = ? AND mes < ? ORDER BY mes DESC LIMIT 1", String.class, dueno,
				mes);
		if (anteriores.isEmpty()) {
			return FIJOS;
		}
		return gastos.findByDuenoAndMesOrderByPosicionAsc(dueno, anteriores.get(0)).stream().filter(Gasto::isFijo)
				.map(GastoService::item).toList();
	}

	/**
	 * Deja el mes anotado (copiando lo que se mostraba) y devuelve sus gastos por el id con el que
	 * se mostraban: así se puede editar un fijo que venía del mes anterior.
	 */
	private Map<String, Gasto> editables(String dueno, String mes) {
		Map<String, Gasto> porId = new LinkedHashMap<>();
		if (!anotado(dueno, mes)) {
			List<Reporte.GastoItem> mostrados = delMes(dueno, mes);
			int nuevo = jdbc.update("INSERT INTO gasto_mes (dueno, mes) VALUES (?, ?) ON CONFLICT DO NOTHING", dueno,
					mes);
			if (nuevo == 1) {
				int posicion = 0;
				for (Reporte.GastoItem i : mostrados) {
					porId.put(i.id(), gastos.saveAndFlush(new Gasto(dueno, mes, posicion++, i.nombre(), i.monto(), i.fijo())));
				}
				return porId;
			}
		}
		gastos.findByDuenoAndMesOrderByPosicionAsc(dueno, mes).forEach(g -> porId.put(g.getId().toString(), g));
		return porId;
	}

	@Transactional
	public void agregar(UsuarioActual yo, GastoRequest d) {
		String dueno = dueno(yo);
		Limpio l = revisar(d);
		Map<String, Gasto> lista = editables(dueno, l.mes());
		if (lista.size() >= MAX_GASTOS) {
			throw BusinessException.conflict("NO_VALIDO", "Máximo 40 gastos por mes");
		}
		int posicion = lista.values().stream().mapToInt(Gasto::getPosicion).max().orElse(-1) + 1;
		gastos.save(new Gasto(dueno, l.mes(), posicion, l.nombre(), l.monto(), l.fijo()));
	}

	@Transactional
	public void editar(UsuarioActual yo, String id, GastoRequest d) {
		String dueno = dueno(yo);
		Limpio l = revisar(d);
		Gasto g = buscar(editables(dueno, l.mes()), id);
		BigDecimal adelantado = adelantado(g.getId());
		if (l.monto().compareTo(adelantado) < 0) {
			throw BusinessException.conflict("NO_VALIDO",
					"Ya se adelantaron " + q(adelantado) + ": el total no puede ser menor");
		}
		g.cambiar(l.nombre(), l.monto(), l.fijo());
	}

	// ─── Adelantos (abonos a un gasto del mes) ───

	private BigDecimal adelantado(UUID gastoId) {
		BigDecimal total = jdbc.queryForObject("SELECT COALESCE(SUM(monto), 0) FROM gasto_adelanto WHERE gasto_id = ?",
				BigDecimal.class, gastoId);
		return total == null ? BigDecimal.ZERO : total;
	}

	private static String q(BigDecimal monto) {
		return "Q " + Dinero.redondear(monto).toPlainString();
	}

	/** Un adelanto no puede pasar de lo que falta pagar del gasto. */
	@Transactional
	public void agregarAdelanto(UsuarioActual yo, String id, AdelantoRequest d) {
		String dueno = dueno(yo);
		if (d == null) {
			throw invalido("Escribe el monto");
		}
		String mes = mes(d.mes()).toString();
		LocalDate dia = diaDelAdelanto(d.dia());
		BigDecimal monto = d.monto();
		if (monto == null || monto.signum() <= 0) {
			throw invalido("El adelanto debe ser mayor que cero");
		}
		if (monto.stripTrailingZeros().scale() > 2) {
			throw invalido("Máximo 2 decimales");
		}
		Gasto g = buscar(editables(dueno, mes), id);
		if (g.getMonto().signum() == 0) {
			throw BusinessException.conflict("NO_VALIDO", "Primero escribe cuánto es el gasto del mes");
		}
		BigDecimal queda = g.getMonto().subtract(adelantado(g.getId()));
		if (monto.compareTo(queda) > 0) {
			throw BusinessException.conflict("NO_VALIDO", "Con este adelanto pasa del total: quedan " + q(queda));
		}
		jdbc.update("INSERT INTO gasto_adelanto (gasto_id, dia, monto, de_caja, registrado_por) VALUES (?, ?, ?, ?, ?)",
				g.getId(), Date.valueOf(dia), monto, Boolean.TRUE.equals(d.deCaja()), yo.nombre());
	}

	@Transactional
	public void quitarAdelanto(UsuarioActual yo, String id, UUID adelantoId, String mes) {
		String dueno = dueno(yo);
		Gasto g = buscar(editables(dueno, mes(mes).toString()), id);
		if (jdbc.update("DELETE FROM gasto_adelanto WHERE id = ? AND gasto_id = ?", adelantoId, g.getId()) == 0) {
			throw BusinessException.notFound("Ese adelanto ya no existe");
		}
	}

	private LocalDate diaDelAdelanto(String dia) {
		LocalDate hoy = hora.hoy();
		if (dia == null || dia.isBlank()) {
			return hoy;
		}
		LocalDate d;
		try {
			d = LocalDate.parse(dia);
		} catch (DateTimeParseException e) {
			throw invalido("Fecha no válida");
		}
		if (d.isAfter(hoy)) {
			throw BusinessException.conflict("NO_VALIDO", "Ese día todavía no llega");
		}
		return d;
	}

	@Transactional
	public void quitar(UsuarioActual yo, String id, String mes) {
		String dueno = dueno(yo);
		String m = mes(mes).toString();
		gastos.delete(buscar(editables(dueno, m), id));
	}

	private static Gasto buscar(Map<String, Gasto> lista, String id) {
		Gasto g = lista.get(id);
		if (g == null) {
			throw BusinessException.notFound("Ese gasto ya no existe");
		}
		return g;
	}

	private record Limpio(String mes, String nombre, BigDecimal monto, boolean fijo) {
	}

	private Limpio revisar(GastoRequest d) {
		if (d == null) {
			throw invalido("Escribe qué gasto es");
		}
		String m = mes(d.mes()).toString();
		String nombre = d.nombre() == null ? "" : d.nombre().strip();
		if (nombre.length() < 2) {
			throw invalido("Escribe qué gasto es");
		}
		if (nombre.length() > 60) {
			throw invalido("Máximo 60 caracteres");
		}
		BigDecimal monto = d.monto();
		if (monto == null) {
			throw invalido("Escribe el monto");
		}
		if (monto.signum() < 0) {
			throw invalido("El monto no puede ser negativo");
		}
		if (monto.compareTo(MAXIMO) > 0) {
			throw invalido("Revisa el monto");
		}
		if (monto.stripTrailingZeros().scale() > 2) {
			throw invalido("Máximo 2 decimales");
		}
		return new Limpio(m, nombre, monto, Boolean.TRUE.equals(d.fijo()));
	}
}
