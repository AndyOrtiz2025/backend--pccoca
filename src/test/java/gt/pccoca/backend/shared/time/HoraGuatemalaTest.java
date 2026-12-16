package gt.pccoca.backend.shared.time;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class HoraGuatemalaTest {

	private static HoraGuatemala a(String instante) {
		return new HoraGuatemala(Clock.fixed(Instant.parse(instante), ZoneOffset.UTC));
	}

	@Test
	void hoyEsElDiaDeGuatemalaNoElDeUtc() {
		// 1 de diciembre 03:00 UTC = 30 de noviembre 21:00 en Guatemala.
		HoraGuatemala hora = a("2026-12-01T03:00:00Z");

		assertThat(hora.hoy()).isEqualTo(LocalDate.of(2026, 11, 30));
		assertThat(hora.mesActual()).isEqualTo(YearMonth.of(2026, 11));
	}

	@Test
	void elDiaCambiaALas6DeLaMananaUtc() {
		assertThat(a("2026-12-01T05:59:59Z").hoy()).isEqualTo(LocalDate.of(2026, 11, 30));
		assertThat(a("2026-12-01T06:00:00Z").hoy()).isEqualTo(LocalDate.of(2026, 12, 1));
	}

	@Test
	void elRangoDelMesVaDeMedianocheAMedianocheEnGuatemala() {
		HoraGuatemala.RangoFechas noviembre = HoraGuatemala.rangoDelMes(YearMonth.of(2026, 11));

		assertThat(noviembre.desde()).isEqualTo(Instant.parse("2026-11-01T06:00:00Z"));
		assertThat(noviembre.hasta()).isEqualTo(Instant.parse("2026-12-01T06:00:00Z"));
	}

	@Test
	void losPlazosSeCuentanPorDiasCalendarioDeGuatemala() {
		// Lunes 23:00 → martes 08:00 en Guatemala: 1 día, aunque solo pasaron 9 horas.
		Instant lunesNoche = Instant.parse("2026-11-24T05:00:00Z");
		Instant martesManana = Instant.parse("2026-11-24T14:00:00Z");
		assertThat(HoraGuatemala.diasCalendario(lunesNoche, martesManana)).isEqualTo(1);

		// Mismo día en Guatemala aunque en UTC ya sea otro día.
		Instant tarde = Instant.parse("2026-11-24T22:00:00Z");
		Instant noche = Instant.parse("2026-11-25T04:00:00Z");
		assertThat(HoraGuatemala.diasCalendario(tarde, noche)).isZero();

		assertThat(HoraGuatemala.diasCalendario(lunesNoche, Instant.parse("2026-11-27T20:00:00Z"))).isEqualTo(4);
	}
}
