package gt.pccoca.backend.clientes.service;

import static gt.pccoca.backend.clientes.service.ReglasCliente.invalido;

import gt.pccoca.backend.clientes.service.ReglasCliente.TipoDato;
import gt.pccoca.backend.shared.Textos;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Datos de la ficha con formato fijo además de DPI, NIT, teléfono y correo: fechas (nacimiento,
 * vencimiento), número de cuenta, afiliación del IGSS, placa y pasaporte. Igual que
 * lib/reglas/clientes.ts del front.
 */
final class DatosConFormato {

	private static final Pattern PALABRA_FECHA = Pattern.compile("\\b(?:fecha|nacimiento|nacio|cumpleanos|vence|vencimiento)\\b");
	private static final Pattern PALABRA_NACIMIENTO = Pattern.compile("\\b(?:nacimiento|nacio|cumpleanos)\\b");
	private static final Pattern PALABRA_CUENTA = Pattern.compile("\\bcuenta\\b");
	private static final Pattern PALABRA_IGSS = Pattern.compile("igss|\\bafiliacion\\b");
	private static final Pattern PALABRA_PLACA = Pattern.compile("\\bplaca\\b");
	private static final Pattern FECHA = Pattern.compile("^(\\d{2})/(\\d{2})/(\\d{4})$");
	private static final Pattern CUENTA = Pattern.compile("^[\\d-]+$");
	private static final Pattern PLACA = Pattern.compile("^([A-Z]{1,3})(\\d{3})([A-Z]{3})$");
	private static final Pattern PASAPORTE = Pattern.compile("^[A-Z0-9]{6,12}$");
	private static final Pattern NO_DIGITOS = Pattern.compile("\\D");
	private static final Pattern ESPACIOS = Pattern.compile("\\s");
	private static final Pattern ESPACIOS_GUIONES = Pattern.compile("[\\s-]");
	private static final int MAX_EDAD = 120;

	private DatosConFormato() {
	}

	/** {@code n}: el nombre del dato ya sin tildes, en minúsculas y solo con letras. */
	static TipoDato tipo(String n) {
		if (PALABRA_FECHA.matcher(n).find()) {
			return TipoDato.FECHA;
		}
		if (PALABRA_CUENTA.matcher(n).find()) {
			return TipoDato.CUENTA;
		}
		if (PALABRA_IGSS.matcher(n).find()) {
			return TipoDato.IGSS;
		}
		if (PALABRA_PLACA.matcher(n).find()) {
			return TipoDato.PLACA;
		}
		if (n.contains("pasaporte")) {
			return TipoDato.PASAPORTE;
		}
		return TipoDato.TEXTO;
	}

	static boolean esNacimiento(String nombre) {
		return PALABRA_NACIMIENTO.matcher(Textos.normalizar(nombre)).find();
	}

	/** dd/mm/aaaa, una fecha que exista. La de nacimiento no puede ser futura ni de hace más de 120 años. */
	static String fecha(String v, boolean nacimiento, LocalDate hoy) {
		Matcher m = FECHA.matcher(v);
		if (!m.matches()) {
			throw invalido("Escribe la fecha como dd/mm/aaaa (ej. 15/10/1992)");
		}
		LocalDate f;
		try {
			f = LocalDate.of(Integer.parseInt(m.group(3)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)));
		} catch (DateTimeException | NumberFormatException e) {
			throw invalido("Esa fecha no existe");
		}
		if (nacimiento && f.isAfter(hoy)) {
			throw invalido("La fecha de nacimiento no puede ser después de hoy");
		}
		if (nacimiento && f.isBefore(hoy.minusYears(MAX_EDAD))) {
			throw invalido("Revisa el año de nacimiento");
		}
		if (f.getYear() < 1900 || f.getYear() > 2100) {
			throw invalido("Revisa el año");
		}
		return v;
	}

	/** Solo números (y guiones), de 6 a 20 números. */
	static String cuenta(String v) {
		String limpio = ESPACIOS.matcher(v).replaceAll("");
		int digitos = NO_DIGITOS.matcher(limpio).replaceAll("").length();
		if (!CUENTA.matcher(limpio).matches() || digitos < 6 || digitos > 20) {
			throw invalido("El número de cuenta lleva solo números (de 6 a 20)");
		}
		return limpio;
	}

	/** De 9 a 13 números (hoy muchas afiliaciones son el mismo CUI del DPI). */
	static String igss(String v) {
		String limpio = ESPACIOS_GUIONES.matcher(v).replaceAll("");
		if (!limpio.chars().allMatch(Character::isDigit) || limpio.length() < 9 || limpio.length() > 13) {
			throw invalido("La afiliación del IGSS lleva de 9 a 13 números");
		}
		return limpio;
	}

	/** "p 123abc" → "P-123ABC". */
	static String placa(String v) {
		Matcher m = PLACA.matcher(ESPACIOS_GUIONES.matcher(v.toUpperCase(Locale.ROOT)).replaceAll(""));
		if (!m.matches()) {
			throw invalido("Placa no válida (ej. P-123ABC)");
		}
		return m.group(1) + "-" + m.group(2) + m.group(3);
	}

	static String pasaporte(String v) {
		String limpio = ESPACIOS_GUIONES.matcher(v.toUpperCase(Locale.ROOT)).replaceAll("");
		if (!PASAPORTE.matcher(limpio).matches()) {
			throw invalido("Pasaporte no válido (letras y números, de 6 a 12)");
		}
		return limpio;
	}
}
