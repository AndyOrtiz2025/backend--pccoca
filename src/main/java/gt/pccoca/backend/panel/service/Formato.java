package gt.pccoca.backend.panel.service;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Textos de dinero como los muestra el front. */
final class Formato {

	private Formato() {
	}

	/** "Q 1,234.50", como formatQ del front. */
	static String q(BigDecimal monto) {
		String signo = monto.signum() < 0 ? "-" : "";
		return signo + "Q " + new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US)).format(monto.abs());
	}
}
