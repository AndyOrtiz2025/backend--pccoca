package gt.pccoca.backend.comunicacion.service;

import gt.pccoca.backend.comunicacion.entity.Recordatorio;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** Las cuentas de fechas de los recordatorios, igual que en el front (reglas/recordatorios.ts). */
public final class ReglasRecordatorio {

	private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy h:mm");

	private ReglasRecordatorio() {
	}

	/**
	 * Fecha de la vez número {@code n} (0 = la primera). Por mes o por año se cuenta desde la primera
	 * fecha: si era el 31 y el mes no tiene 31, toca el último día del mes (y al siguiente vuelve al 31).
	 */
	static LocalDateTime fechaDeVez(LocalDateTime inicio, String unidad, int cada, int n) {
		if (Recordatorio.UNA_VEZ.equals(unidad) || n == 0) {
			return inicio;
		}
		long paso = (long) cada * n;
		return switch (unidad) {
			case "dias" -> inicio.plusDays(paso);
			case "semanas" -> inicio.plusWeeks(paso);
			case "meses" -> inicio.plusMonths(paso);
			default -> inicio.plusYears(paso);
		};
	}

	static Instant enGuatemala(LocalDateTime local) {
		return local.atZone(HoraGuatemala.ZONA).toInstant();
	}

	/** Cuándo toca la vez actual. */
	public static Instant proxima(Recordatorio r) {
		return enGuatemala(fechaDeVez(r.getInicio(), r.getRepetirUnidad(), r.getRepetirCada(), r.getVez()));
	}

	/** Desde cuándo avisa: la fecha que toca, o la hora a la que lo pospuso si es después. */
	public static Instant avisaDesde(Recordatorio r) {
		Instant proxima = proxima(r);
		return r.getPospuestoHasta() != null && r.getPospuestoHasta().isAfter(proxima) ? r.getPospuestoHasta() : proxima;
	}

	/** ¿Está avisando? (activo, ya llegó la fecha y no está pospuesto). */
	public static boolean toca(Recordatorio r, Instant ahora) {
		return !r.terminado() && !avisaDesde(r).isAfter(ahora);
	}

	/** La siguiente vez que todavía no llegó (si se atrasó, no avisa por las que ya pasaron). */
	static int siguienteVez(Recordatorio r, Instant ahora) {
		if (Recordatorio.UNA_VEZ.equals(r.getRepetirUnidad())) {
			return r.getVez();
		}
		int vez = r.getVez() + 1;
		while (!enGuatemala(fechaDeVez(r.getInicio(), r.getRepetirUnidad(), r.getRepetirCada(), vez)).isAfter(ahora)) {
			vez++;
		}
		return vez;
	}

	/** "Te avisa cada día", "Te avisa cada 2 horas"… */
	public static String textoInsistir(int horas) {
		if (horas >= 24 && horas % 24 == 0) {
			return horas == 24 ? "Te avisa cada día" : "Te avisa cada " + horas / 24 + " días";
		}
		return horas == 1 ? "Te avisa cada hora" : "Te avisa cada " + horas + " horas";
	}

	/** "Mañana a las 8:00 a. m." en Guatemala. */
	static Instant mananaALasOcho(Instant ahora) {
		LocalDate hoy = HoraGuatemala.diaDe(ahora);
		return enGuatemala(hoy.plusDays(1).atTime(LocalTime.of(8, 0)));
	}

	/** "05/12/2026 8:00 a. m." en hora de Guatemala. */
	static String texto(Instant momento) {
		LocalDateTime local = LocalDateTime.ofInstant(momento, HoraGuatemala.ZONA);
		return local.format(FECHA_HORA) + (local.getHour() < 12 ? " a. m." : " p. m.");
	}
}
