package gt.pccoca.backend.panel.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class CuadreMensualTest {

	@Test
	void avisaUnDiaAntesYElUltimoDia() {
		// 30 de diciembre y 31 de diciembre a mediodía de Guatemala.
		assertThat(NotificacionService.cuadreMensual(Instant.parse("2026-12-30T18:00:00Z"))).hasSize(1);
		assertThat(NotificacionService.cuadreMensual(Instant.parse("2026-12-31T18:00:00Z"))).hasSize(1);
		assertThat(NotificacionService.cuadreMensual(Instant.parse("2026-12-15T18:00:00Z"))).isEmpty();
		// Febrero: el 27 y el 28.
		assertThat(NotificacionService.cuadreMensual(Instant.parse("2027-02-27T18:00:00Z"))).hasSize(1);
		assertThat(NotificacionService.cuadreMensual(Instant.parse("2027-02-26T18:00:00Z"))).isEmpty();
	}
}
