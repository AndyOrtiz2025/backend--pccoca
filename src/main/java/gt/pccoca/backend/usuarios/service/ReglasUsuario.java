package gt.pccoca.backend.usuarios.service;

import gt.pccoca.backend.shared.exception.FieldValidationException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Reglas de usuarios y contraseñas, iguales a las del frontend
 * ({@code src/schemas/usuario.schema.ts} y {@code sugerirUsuario} en {@code api-usuarios.ts}).
 */
public final class ReglasUsuario {

	public static final int MIN_CONTRASENA = 8;
	public static final int MAX_CONTRASENA = 24;
	/** BCrypt solo usa los primeros 72 bytes. */
	public static final int MAX_BYTES_BCRYPT = 72;

	private static final Pattern FORMATO_USUARIO = Pattern.compile("^[a-z0-9.]{3,20}$");
	private static final Pattern LETRA = Pattern.compile("\\p{L}");
	private static final Pattern NUMERO = Pattern.compile("\\d");
	private static final Pattern MARCAS = Pattern.compile("\\p{M}");

	private ReglasUsuario() {
	}

	/** null si la contraseña cumple; si no, el mensaje (el mismo del front). */
	public static String problemaContrasena(String contrasena) {
		if (contrasena == null || contrasena.isEmpty()) {
			return "Escribe la contraseña";
		}
		if (contrasena.length() < MIN_CONTRASENA) {
			return "Mínimo " + MIN_CONTRASENA + " caracteres";
		}
		if (contrasena.length() > MAX_CONTRASENA || contrasena.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES_BCRYPT) {
			return "Máximo " + MAX_CONTRASENA + " caracteres";
		}
		if (!LETRA.matcher(contrasena).find()) {
			return "Debe llevar al menos una letra";
		}
		if (!NUMERO.matcher(contrasena).find()) {
			return "Debe llevar al menos un número";
		}
		if (!contrasena.strip().equals(contrasena)) {
			return "No puede empezar ni terminar con espacios";
		}
		return null;
	}

	/** Revisa la contraseña nueva y que la confirmación coincida (si vino). */
	public static void validarNueva(String nueva, String confirmar) {
		String problema = problemaContrasena(nueva);
		if (problema != null) {
			throw FieldValidationException.of("nueva", problema);
		}
		if (confirmar != null && !confirmar.equals(nueva)) {
			throw FieldValidationException.of("confirmar", "Las contraseñas no coinciden");
		}
	}

	/** "Luis " → "luis". Lanza 400 si no cumple el formato. */
	public static String normalizarUsuario(String usuario) {
		String limpio = usuario == null ? "" : usuario.strip().toLowerCase(Locale.ROOT);
		if (!FORMATO_USUARIO.matcher(limpio).matches()) {
			throw FieldValidationException.of("usuario", "De 3 a 20: solo letras sin tilde, números y punto");
		}
		return limpio;
	}

	/** "55123344" o "5512-3344" → "5512-3344"; vacío → null. Lanza 400 si no son 8 números. */
	public static String normalizarTelefono(String telefono) {
		if (telefono == null) {
			return null;
		}
		String digitos = telefono.replaceAll("\\D", "");
		if (digitos.isEmpty()) {
			return null;
		}
		if (digitos.length() != 8) {
			throw FieldValidationException.of("telefono", "El teléfono lleva 8 números");
		}
		return digitos.substring(0, 4) + "-" + digitos.substring(4);
	}

	/** Nombre sin espacios de más. Lanza 400 si queda muy corto o largo. */
	public static String normalizarNombre(String nombre) {
		String limpio = nombre == null ? "" : nombre.strip().replaceAll("\\s+", " ");
		if (limpio.length() < 2) {
			throw FieldValidationException.of("nombre", "Escribe el nombre");
		}
		if (limpio.length() > 60) {
			throw FieldValidationException.of("nombre", "Máximo 60 caracteres");
		}
		return limpio;
	}

	/** Sin tildes y en minúsculas: "Pérez" → "perez". */
	public static String sinTildes(String texto) {
		String descompuesto = Normalizer.normalize(texto == null ? "" : texto, Normalizer.Form.NFD);
		return MARCAS.matcher(descompuesto).replaceAll("").toLowerCase(Locale.ROOT).strip();
	}

	/**
	 * Sugiere un usuario libre: "Luis Pérez" → "luis"; si ya existe, "luis.p", "luis.pe"… y al
	 * final "luis2", "luis3"… Los usuarios de empleados eliminados cuentan como ocupados.
	 */
	public static String sugerirUsuario(String nombre, Predicate<String> ocupado) {
		String[] partes = sinTildes(nombre).replaceAll("[^a-z ]", "").strip().split("\\s+");
		String primera = partes.length > 0 && !partes[0].isEmpty() ? partes[0] : "empleado";
		String base = primera.substring(0, Math.min(16, primera.length()));
		if (base.length() >= 3 && !ocupado.test(base)) {
			return base;
		}
		String apellido = partes.length > 1 ? partes[1] : "";
		for (int i = 1; i <= apellido.length(); i++) {
			String opcion = base + "." + apellido.substring(0, i);
			if (opcion.length() <= 20 && opcion.length() >= 3 && !ocupado.test(opcion)) {
				return opcion;
			}
		}
		for (int n = 2;; n++) {
			if (!ocupado.test(base + n)) {
				return base + n;
			}
		}
	}
}
