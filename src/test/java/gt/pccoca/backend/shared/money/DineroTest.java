package gt.pccoca.backend.shared.money;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class DineroTest {

	@Test
	void redondeaACentavosHaciaArribaEnLaMitad() {
		assertThat(Dinero.redondear(new BigDecimal("0.125"))).isEqualByComparingTo("0.13");
		assertThat(Dinero.redondear(new BigDecimal("0.124"))).isEqualByComparingTo("0.12");
		assertThat(Dinero.redondear(new BigDecimal("12.5"))).hasToString("12.50");
	}

	@Test
	void nullCuentaComoCero() {
		assertThat(Dinero.redondear(null)).hasToString("0.00");
	}

	@Test
	void multiplicaPrecioPorCantidad() {
		assertThat(Dinero.multiplicar(new BigDecimal("3.35"), 3)).hasToString("10.05");
		assertThat(Dinero.multiplicar(new BigDecimal("0.10"), 3)).hasToString("0.30");
	}

	@Test
	void soloLosMontosMayoresACeroSonPositivos() {
		assertThat(Dinero.esPositivo(new BigDecimal("0.01"))).isTrue();
		assertThat(Dinero.esPositivo(BigDecimal.ZERO)).isFalse();
		assertThat(Dinero.esPositivo(null)).isFalse();
	}
}
