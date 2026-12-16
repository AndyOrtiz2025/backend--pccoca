package gt.pccoca.backend.comunicacion.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class ReglasRecordatorioTest {

	private static final LocalDateTime DIA_31 = LocalDateTime.parse("2026-01-31T08:00");

	@Test
	void porMesSeCuentaDesdeLaPrimeraFecha() {
		assertThat(ReglasRecordatorio.fechaDeVez(DIA_31, "meses", 1, 1)).isEqualTo("2026-02-28T08:00");
		assertThat(ReglasRecordatorio.fechaDeVez(DIA_31, "meses", 1, 2)).isEqualTo("2026-03-31T08:00");
		assertThat(ReglasRecordatorio.fechaDeVez(DIA_31, "anios", 1, 1)).isEqualTo("2027-01-31T08:00");
		assertThat(ReglasRecordatorio.fechaDeVez(DIA_31, "semanas", 2, 1)).isEqualTo("2026-02-14T08:00");
		assertThat(ReglasRecordatorio.fechaDeVez(DIA_31, "dias", 15, 2)).isEqualTo("2026-03-02T08:00");
		assertThat(ReglasRecordatorio.fechaDeVez(DIA_31, "una_vez", 1, 5)).isEqualTo(DIA_31);
	}

	@Test
	void horaDeGuatemalaYTexto() {
		Instant ocho = ReglasRecordatorio.enGuatemala(DIA_31);
		assertThat(ocho).isEqualTo(Instant.parse("2026-01-31T14:00:00Z"));
		assertThat(ReglasRecordatorio.texto(ocho)).isEqualTo("31/01/2026 8:00 a. m.");
		assertThat(ReglasRecordatorio.texto(Instant.parse("2026-01-31T21:30:00Z"))).isEqualTo("31/01/2026 3:30 p. m.");
		assertThat(ReglasRecordatorio.mananaALasOcho(Instant.parse("2026-01-31T05:00:00Z")))
				.isEqualTo(Instant.parse("2026-01-31T14:00:00Z"));
	}

	@Test
	void deUnaVezNoBuscaOtraFecha() {
		gt.pccoca.backend.comunicacion.entity.Recordatorio r = new gt.pccoca.backend.comunicacion.entity.Recordatorio(
				"paola", new gt.pccoca.backend.comunicacion.entity.Recordatorio.Datos("Llamar", null, null, DIA_31,
						"una_vez", 1, 24),
				Instant.parse("2026-01-01T00:00:00Z"));
		assertThat(ReglasRecordatorio.siguienteVez(r, Instant.parse("2026-12-01T00:00:00Z"))).isZero();
	}
}
