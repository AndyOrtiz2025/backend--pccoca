package gt.pccoca.backend.shared;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Textos en español, iguales a los del front ({@code lib/reglas/busqueda.ts} y
 * {@code lib/presentacion.ts}): comparar sin tildes, plurales y concordancia de género.
 */
public final class Textos {

	private static final Pattern MARCAS = Pattern.compile("\\p{M}");
	private static final Pattern ESPACIOS = Pattern.compile("\\s+");

	/** Plurales conocidos de paquetes y unidades. */
	private static final Map<String, String> PLURALES = Map.ofEntries(
			Map.entry("caja", "Cajas"), Map.entry("paquete", "Paquetes"), Map.entry("bolsa", "Bolsas"),
			Map.entry("resma", "Resmas"), Map.entry("docena", "Docenas"), Map.entry("ciento", "Cientos"),
			Map.entry("fardo", "Fardos"), Map.entry("rollo", "Rollos"), Map.entry("block", "Blocks"),
			Map.entry("bote", "Botes"), Map.entry("tubo", "Tubos"), Map.entry("sobre", "Sobres"),
			Map.entry("estuche", "Estuches"), Map.entry("blíster", "Blísteres"), Map.entry("display", "Displays"),
			Map.entry("set", "Sets"), Map.entry("unidad", "Unidades"), Map.entry("metro", "Metros"),
			Map.entry("yarda", "Yardas"), Map.entry("pliego", "Pliegos"), Map.entry("hoja", "Hojas"),
			Map.entry("pieza", "Piezas"), Map.entry("par", "Pares"), Map.entry("libra", "Libras"));

	private Textos() {
	}

	/** Minúsculas, sin tildes y sin espacios de más: "  Útiles  Escolares " → "utiles escolares". */
	public static String normalizar(String texto) {
		if (texto == null) {
			return "";
		}
		String sinTildes = MARCAS.matcher(Normalizer.normalize(texto, Normalizer.Form.NFD)).replaceAll("");
		return ESPACIOS.matcher(sinTildes.toLowerCase(Locale.ROOT).strip()).replaceAll(" ");
	}

	/** Espacios de más fuera: "  útiles   escolares " → "útiles escolares". */
	public static String limpiar(String texto) {
		return texto == null ? null : ESPACIOS.matcher(texto.strip()).replaceAll(" ");
	}

	/** null si viene vacío. */
	public static String vacioANull(String texto) {
		String limpio = limpiar(texto);
		return limpio == null || limpio.isEmpty() ? null : limpio;
	}

	/** Distancia de edición (cuántas letras hay que cambiar). */
	public static int distancia(String a, String b) {
		if (a.equals(b)) {
			return 0;
		}
		int[] fila = new int[b.length() + 1];
		for (int j = 0; j <= b.length(); j++) {
			fila[j] = j;
		}
		for (int i = 1; i <= a.length(); i++) {
			int anterior = fila[0];
			fila[0] = i;
			for (int j = 1; j <= b.length(); j++) {
				int tmp = fila[j];
				fila[j] = Math.min(Math.min(fila[j] + 1, fila[j - 1] + 1),
						anterior + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
				anterior = tmp;
			}
		}
		return fila[b.length()];
	}

	/** Plural de un nombre de paquete o unidad: los conocidos, o la regla del español. */
	public static String plural(String singular) {
		String conocido = PLURALES.get(singular.toLowerCase(Locale.ROOT));
		if (conocido != null) {
			return conocido;
		}
		if (singular.matches("(?iu).*[aeiouáéó]$")) {
			return singular + "s";
		}
		if (singular.matches("(?i).*z$")) {
			return singular.substring(0, singular.length() - 1) + "ces";
		}
		// Cartón → Cartones: la tilde de la última sílaba se pierde al agregar "es".
		String sinTilde = singular.replaceAll("[áÁ](?=[ns]$)", "a").replaceAll("[éÉ](?=[ns]$)", "e")
				.replaceAll("[íÍ](?=[ns]$)", "i").replaceAll("[óÓ](?=[ns]$)", "o").replaceAll("[úÚ](?=[ns]$)", "u");
		return sinTilde + "es";
	}

	/** ¿Es femenino? la caja, la bolsa, la unidad; el rollo, el paquete. */
	public static boolean esFemenino(String singular) {
		return singular.strip().matches("(?i).*[ad]$");
	}

	/** Termina un adjetivo según el nombre: cerradas/cerrados, tantas/tantos. */
	public static String concordar(String raiz, String singular, boolean plural) {
		return raiz + (esFemenino(singular) ? "a" : "o") + (plural ? "s" : "");
	}

	/** "3 cajas", "1 caja", "5 unidades" (en minúscula). */
	public static String cantidadCon(String singular, int cantidad) {
		return cantidad + " " + (cantidad == 1 ? singular : plural(singular)).toLowerCase(Locale.ROOT);
	}

	/** Une una lista en un texto separado por comas (para los convertidores de la base). */
	public static String unir(List<String> valores) {
		return valores == null || valores.isEmpty() ? null : String.join(",", valores);
	}
}
