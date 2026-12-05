package gt.pccoca.backend.shared.money;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Dinero en quetzales: siempre {@link BigDecimal} con 2 decimales y redondeo HALF_UP (Q 0.125 →
 * Q 0.13). Nunca double: 0.1 + 0.2 no da 0.3.
 */
public final class Dinero {

	public static final int DECIMALES = 2;
	public static final RoundingMode REDONDEO = RoundingMode.HALF_UP;
	public static final BigDecimal CERO = BigDecimal.ZERO.setScale(DECIMALES);

	private Dinero() {
	}

	/** Redondea a centavos. null cuenta como Q 0.00. */
	public static BigDecimal redondear(BigDecimal monto) {
		return monto == null ? CERO : monto.setScale(DECIMALES, REDONDEO);
	}

	/** precio × cantidad, redondeado a centavos. */
	public static BigDecimal multiplicar(BigDecimal precio, long cantidad) {
		return redondear(redondear(precio).multiply(BigDecimal.valueOf(cantidad)));
	}

	public static boolean esPositivo(BigDecimal monto) {
		return monto != null && monto.signum() > 0;
	}
}
