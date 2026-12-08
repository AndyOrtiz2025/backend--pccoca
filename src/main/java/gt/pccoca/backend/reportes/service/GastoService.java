package gt.pccoca.backend.reportes.service;

import gt.pccoca.backend.reportes.dto.GastoRequest;
import gt.pccoca.backend.reportes.dto.Reporte;
import gt.pccoca.backend.reportes.entity.Gasto;
import gt.pccoca.backend.reportes.repository.GastoRepository;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
			new Reporte.GastoItem("fijo-agua", "Agua", BigDecimal.ZERO, true),
			new Reporte.GastoItem("fijo-luz", "Luz", BigDecimal.ZERO, true),
			new Reporte.GastoItem("fijo-internet", "Internet", BigDecimal.ZERO, true),
			new Reporte.GastoItem("fijo-alquiler", "Alquiler", BigDecimal.ZERO, true));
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
		return new Reporte.GastoItem(g.getId().toString(), g.getNombre(), g.getMonto(), g.isFijo());
	}

	/** Los gastos que salen en el reporte de ese mes. */
	@Transactional(readOnly = true)
	public List<Reporte.GastoItem> delMes(String dueno, String mes) {
		if (anotado(dueno, mes)) {
			return gastos.findByDuenoAndMesOrderByPosicionAsc(dueno, mes).stream().map(GastoService::item).toList();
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
					porId.put(i.id(), gastos.save(new Gasto(dueno, mes, posicion++, i.nombre(), i.monto(), i.fijo())));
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
		buscar(editables(dueno, l.mes()), id).cambiar(l.nombre(), l.monto(), l.fijo());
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
