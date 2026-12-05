package gt.pccoca.backend.shared.time;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Component;

/**
 * "Hoy", "este mes" y plazos en días, siempre en hora de Guatemala (UTC-6, sin horario de
 * verano). Las fechas se guardan y viajan en UTC; esto solo decide a qué día pertenecen.
 *
 * <p>Usa el {@link Clock} inyectado para que las pruebas puedan fijar la fecha.
 */
@Component
public class HoraGuatemala {

	public static final ZoneId ZONA = ZoneId.of("America/Guatemala");

	private final Clock clock;

	public HoraGuatemala(Clock clock) {
		this.clock = clock;
	}

	/** El momento actual (UTC). */
	public Instant ahora() {
		return Instant.now(clock);
	}

	/** El día de hoy en Guatemala. */
	public LocalDate hoy() {
		return LocalDate.now(clock.withZone(ZONA));
	}

	/** El mes actual en Guatemala (para reportes: "2026-11"). */
	public YearMonth mesActual() {
		return YearMonth.now(clock.withZone(ZONA));
	}

	/** Día de Guatemala al que pertenece un momento. */
	public static LocalDate diaDe(Instant momento) {
		return momento.atZone(ZONA).toLocalDate();
	}

	/** Inicio del día en Guatemala (00:00), en UTC. */
	public static Instant inicioDelDia(LocalDate dia) {
		return dia.atStartOfDay(ZONA).toInstant();
	}

	/** Rango del mes en Guatemala: desde el día 1 a las 00:00 (incluido) hasta el mes siguiente (excluido). */
	public static RangoFechas rangoDelMes(YearMonth mes) {
		return new RangoFechas(inicioDelDia(mes.atDay(1)), inicioDelDia(mes.plusMonths(1).atDay(1)));
	}

	/**
	 * Días calendario de Guatemala entre dos momentos. Comprado el lunes a las 23:00 y devuelto
	 * el martes a las 08:00 cuenta como 1 día, aunque hayan pasado 9 horas.
	 */
	public static long diasCalendario(Instant desde, Instant hasta) {
		return ChronoUnit.DAYS.between(diaDe(desde), diaDe(hasta));
	}

	/** Rango [desde, hasta). */
	public record RangoFechas(Instant desde, Instant hasta) {
	}
}
