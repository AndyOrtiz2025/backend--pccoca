package gt.pccoca.backend.clientes.service;

import gt.pccoca.backend.shared.Textos;
import gt.pccoca.backend.shared.exception.BusinessException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Revisiones de la ficha del cliente, con los mismos mensajes que el front. */
final class ReglasCliente {

	static final int MAX_NOMBRE = 80;
	static final int MAX_NOMBRE_DATO = 40;
	static final int MAX_VALOR = 120;
	static final int MAX_SERVICIO = 60;
	static final int MAX_USUARIO = 80;
	static final int MAX_CONTRASENA = 24;
	static final int MAX_NOTA_CONTRASENA = 200;
	static final int MAX_NOTA = 500;
	static final int MAX_DATOS = 30;
	static final int MAX_CONTRASENAS = 30;
	static final int MAX_ARCHIVOS = 20;

	static final List<String> DATOS_SUGERIDOS = List.of("DPI", "NIT", "Teléfono", "Correo", "Dirección",
			"Fecha de nacimiento", "Número de cuenta", "Afiliación IGSS", "Placa", "Pasaporte");
	static final List<String> SERVICIOS_SUGERIDOS = List.of("Agencia Virtual SAT", "Correo Gmail", "RENAP", "IGSS");

	private static final Pattern NO_LETRAS = Pattern.compile("[^a-z ]");
	private static final Pattern ES_TELEFONO = Pattern.compile("^(?:telefono|tel|celular|cel|whatsapp)\\b");
	private static final Pattern ES_CORREO = Pattern.compile("^(?:correo|email|e mail)\\b");
	private static final Pattern DPI = Pattern.compile("^\\d{4} ?\\d{5} ?\\d{4}$");
	private static final Pattern TELEFONO = Pattern.compile("^\\d{4}[- ]?\\d{4}$");
	private static final Pattern NIT = Pattern.compile("^(?:\\d{1,12}-[\\dK]|\\d{2,13}|\\d{1,12}K|CF)$");
	private static final Pattern CORREO = Pattern.compile("^[^\\s@]++@[^\\s@.]++(?:\\.[^\\s@.]++)++$");
	private static final Pattern NO_DIGITOS = Pattern.compile("\\D");
	private static final Pattern ESPACIOS_GUIONES = Pattern.compile("[\\s-]");
	private static final Pattern NUMERO = Pattern.compile("^\\d{3,}$");

	private ReglasCliente() {
	}

	enum TipoDato {
		DPI, TELEFONO, NIT, CORREO, FECHA, CUENTA, IGSS, PLACA, PASAPORTE, TEXTO
	}

	static BusinessException invalido(String mensaje) {
		return BusinessException.badRequest("DATOS_INVALIDOS", mensaje);
	}

	static BusinessException conflicto(String mensaje) {
		return BusinessException.conflict("CLIENTE_NO_VALIDO", mensaje);
	}

	static BusinessException muyLargo(int maximo) {
		return invalido(String.format("Máximo %d caracteres", maximo));
	}

	/** "Máximo 30 datos por cliente". */
	static BusinessException limite(int maximo, String que) {
		return conflicto(String.format("Máximo %d %s por cliente", maximo, que));
	}

	/** Obligatorio, sin espacios de más, hasta {@code maximo} caracteres. */
	static String texto(String valor, int maximo, String siFalta) {
		String limpio = valor == null ? "" : valor.strip();
		if (limpio.isEmpty()) {
			throw invalido(siFalta);
		}
		if (limpio.length() > maximo) {
			throw muyLargo(maximo);
		}
		return limpio;
	}

	/** null si viene vacío. */
	static String opcional(String valor, int maximo) {
		if (valor == null || valor.isBlank()) {
			return null;
		}
		String limpio = valor.strip();
		if (limpio.length() > maximo) {
			throw muyLargo(maximo);
		}
		return limpio;
	}

	static String nombreCliente(String nombre) {
		String limpio = Textos.limpiar(nombre == null ? "" : nombre);
		if (limpio.length() < 2) {
			throw invalido("Escribe el nombre");
		}
		if (limpio.length() > MAX_NOMBRE) {
			throw muyLargo(MAX_NOMBRE);
		}
		return limpio;
	}

	/** La contraseña se guarda tal cual (con sus espacios), pero no puede quedar en blanco. */
	static String contrasena(String valor) {
		if (valor == null || valor.isBlank()) {
			throw invalido("Escribe la contraseña");
		}
		if (valor.length() > MAX_CONTRASENA) {
			throw muyLargo(MAX_CONTRASENA);
		}
		return valor;
	}

	/** Qué validación lleva un dato según cómo lo nombró Paola ("Teléfono", "celular", "DPI"…). */
	static TipoDato tipoDeDato(String nombre) {
		String n = NO_LETRAS.matcher(Textos.normalizar(nombre)).replaceAll("");
		if (n.equals("dpi") || n.equals("cui") || n.startsWith("dpi ")) {
			return TipoDato.DPI;
		}
		if (ES_TELEFONO.matcher(n).find()) {
			return TipoDato.TELEFONO;
		}
		if (n.equals("nit") || n.startsWith("nit ")) {
			return TipoDato.NIT;
		}
		if (ES_CORREO.matcher(n).find()) {
			return TipoDato.CORREO;
		}
		return DatosConFormato.tipo(n);
	}

	/** Revisa el valor según el tipo de dato y lo deja con formato ("1588 25684 1306", "5412-8890"). */
	static String valorDato(String nombre, String valor, LocalDate hoy) {
		String v = valor == null ? "" : valor.strip();
		if (v.isEmpty()) {
			throw invalido("Escribe el valor");
		}
		switch (tipoDeDato(nombre)) {
			case DPI -> {
				if (!DPI.matcher(v).matches()) {
					throw invalido("El DPI lleva 13 números (ej. 1588 25684 1306)");
				}
				String d = NO_DIGITOS.matcher(v).replaceAll("");
				return d.substring(0, 4) + " " + d.substring(4, 9) + " " + d.substring(9);
			}
			case TELEFONO -> {
				if (!TELEFONO.matcher(v).matches()) {
					throw invalido("El teléfono lleva 8 números (ej. 5412-8890)");
				}
				String d = NO_DIGITOS.matcher(v).replaceAll("");
				return d.substring(0, 4) + "-" + d.substring(4);
			}
			case NIT -> {
				String nit = v.toUpperCase(Locale.ROOT);
				if (!NIT.matcher(nit).matches()) {
					throw invalido("NIT no válido (ej. 4492019-2)");
				}
				return nit;
			}
			case CORREO -> {
				if (v.length() > MAX_VALOR || !CORREO.matcher(v).matches()) {
					throw invalido("Correo no válido");
				}
				return v.toLowerCase(Locale.ROOT);
			}
			case FECHA -> {
				return DatosConFormato.fecha(v, DatosConFormato.esNacimiento(nombre), hoy);
			}
			case CUENTA -> {
				return DatosConFormato.cuenta(v);
			}
			case IGSS -> {
				return DatosConFormato.igss(v);
			}
			case PLACA -> {
				return DatosConFormato.placa(v);
			}
			case PASAPORTE -> {
				return DatosConFormato.pasaporte(v);
			}
			default -> {
				if (v.length() > MAX_VALOR) {
					throw muyLargo(MAX_VALOR);
				}
				return v;
			}
		}
	}

	/** Sugerencias sin repetir: las de siempre primero y luego las que ya se usaron. */
	static List<String> sugerencias(List<String> base, List<String> usadas) {
		Set<String> vistas = new LinkedHashSet<>();
		List<String> salida = new ArrayList<>();
		List<String> todas = new ArrayList<>(base);
		todas.addAll(usadas);
		for (String s : todas) {
			String clave = Textos.normalizar(s);
			if (!clave.isEmpty() && vistas.add(clave)) {
				salida.add(s.strip());
			}
		}
		return salida;
	}

	/**
	 * ¿El cliente coincide con lo que se busca? Busca en el nombre y en sus datos; los números se
	 * comparan sin espacios ni guiones, así "1588256841306" encuentra "1588 25684 1306".
	 */
	static boolean coincide(String nombre, List<String> valores, String consulta) {
		String q = Textos.normalizar(consulta);
		if (q.isEmpty()) {
			return true;
		}
		List<String> partes = new ArrayList<>();
		partes.add(nombre);
		partes.addAll(valores);
		String texto = Textos.normalizar(String.join(" ", partes));
		if (texto.contains(q)) {
			return true;
		}
		String soloNumeros = ESPACIOS_GUIONES.matcher(q).replaceAll("");
		return NUMERO.matcher(soloNumeros).matches()
				&& ESPACIOS_GUIONES.matcher(texto).replaceAll("").contains(soloNumeros);
	}
}
