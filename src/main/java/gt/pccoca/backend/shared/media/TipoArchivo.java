package gt.pccoca.backend.shared.media;

/**
 * Tipo real de un archivo por sus primeros bytes, no por la extensión ni por lo que diga el
 * navegador (un .exe renombrado a .jpg no pasa). Igual a {@code detectarTipo} del front.
 */
public final class TipoArchivo {

	public static final String PDF = "application/pdf";
	public static final String JPEG = "image/jpeg";
	public static final String PNG = "image/png";
	public static final String WEBP = "image/webp";

	private TipoArchivo() {
	}

	/** El tipo, o null si no es PDF, JPG, PNG ni WebP. */
	public static String detectar(byte[] b) {
		if (b == null) {
			return null;
		}
		if (empieza(b, 0x25, 0x50, 0x44, 0x46)) {
			return PDF;
		}
		if (empieza(b, 0xFF, 0xD8, 0xFF)) {
			return JPEG;
		}
		if (empieza(b, 0x89, 0x50, 0x4E, 0x47)) {
			return PNG;
		}
		if (b.length >= 12 && empieza(b, 0x52, 0x49, 0x46, 0x46) && b[8] == 0x57 && b[9] == 0x45 && b[10] == 0x42
				&& b[11] == 0x50) {
			return WEBP;
		}
		return null;
	}

	public static boolean esImagen(String tipo) {
		return JPEG.equals(tipo) || PNG.equals(tipo) || WEBP.equals(tipo);
	}

	private static boolean empieza(byte[] b, int... firma) {
		if (b.length < firma.length) {
			return false;
		}
		for (int i = 0; i < firma.length; i++) {
			if ((b[i] & 0xFF) != firma[i]) {
				return false;
			}
		}
		return true;
	}
}
