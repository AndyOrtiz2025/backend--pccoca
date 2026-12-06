package gt.pccoca.backend.procesos.service;

import gt.pccoca.backend.procesos.dto.ClienteDto;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.media.TipoArchivo;
import gt.pccoca.backend.shared.money.Dinero;
import gt.pccoca.backend.shared.security.Rol;
import gt.pccoca.backend.shared.security.UsuarioActual;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.web.multipart.MultipartFile;

/**
 * Revisiones de entradas y procesos, con los mismos mensajes que el front. La revisión de archivos
 * ({@link #preparar}) también la usan los clientes frecuentes.
 */
public final class ReglasProceso {

	static final int MAX_ARCHIVOS_ENTRADA = 5;
	static final int MAX_ARCHIVOS_ENTREGA = 10;
	static final long MAX_BYTES = 5L * 1024 * 1024;
	static final BigDecimal MAX_DINERO = BigDecimal.valueOf(100_000);
	private static final Pattern TELEFONO = Pattern.compile("^\\d{4}-?\\d{4}$");
	private static final Pattern RARO = Pattern.compile("[\\x00-\\x1f\\x7f\"<>|:*?]");

	private ReglasProceso() {
	}

	/** Un archivo ya revisado, listo para guardar. */
	public static final class ArchivoListo {

		private final String nombre;
		private final String tipo;
		private final byte[] datos;

		ArchivoListo(String nombre, String tipo, byte[] datos) {
			this.nombre = nombre;
			this.tipo = tipo;
			this.datos = datos;
		}

		public String nombre() {
			return nombre;
		}

		public String tipo() {
			return tipo;
		}

		public byte[] datos() {
			return datos;
		}
	}

	static BusinessException invalido(String mensaje) {
		return BusinessException.badRequest("DATOS_INVALIDOS", mensaje);
	}

	static BusinessException conflicto(String mensaje) {
		return BusinessException.conflict("PROCESO_NO_VALIDO", mensaje);
	}

	/** Paola atiende trámites y Oscar servicios; el empleado no administra ninguno. */
	static String tipoDe(UsuarioActual yo) {
		if (yo.rol() == Rol.PAOLA) {
			return "tramite";
		}
		if (yo.rol() == Rol.OSCAR) {
			return "servicio";
		}
		throw BusinessException.forbidden();
	}

	static ClienteDto cliente(ClienteDto c) {
		if (c == null) {
			throw invalido("Escribe el nombre del cliente");
		}
		String nombre = c.nombre() == null ? "" : c.nombre().strip();
		if (nombre.length() < 2) {
			throw invalido("Escribe el nombre del cliente");
		}
		if (nombre.length() > 100) {
			throw invalido("Máximo 100 caracteres");
		}
		String telefono = c.telefono() == null || c.telefono().isBlank() ? null : c.telefono().strip();
		if (telefono != null && !TELEFONO.matcher(telefono).matches()) {
			throw invalido("Teléfono de 8 dígitos (ej. 5412-8890)");
		}
		return new ClienteDto(nombre, telefono);
	}

	static String opcional(String texto, int maximo) {
		if (texto == null || texto.isBlank()) {
			return null;
		}
		String limpio = texto.strip();
		if (limpio.length() > maximo) {
			throw invalido("Máximo " + maximo + " caracteres");
		}
		return limpio;
	}

	static BigDecimal dinero(BigDecimal valor, String siFalta, String siNegativo) {
		if (valor == null) {
			throw invalido(siFalta);
		}
		if (valor.signum() <= 0) {
			throw invalido(siNegativo);
		}
		if (valor.compareTo(MAX_DINERO) > 0) {
			throw invalido("Revisa el monto");
		}
		if (valor.stripTrailingZeros().scale() > Dinero.DECIMALES) {
			throw invalido("Máximo 2 decimales");
		}
		return Dinero.redondear(valor);
	}

	/** Sin rutas ni caracteres raros (como nombreSeguro del front). */
	static String nombreSeguro(String nombre) {
		String base = nombre == null ? "" : nombre;
		int barra = Math.max(base.lastIndexOf('/'), base.lastIndexOf('\\'));
		String limpio = RARO.matcher(base.substring(barra + 1)).replaceAll("").strip();
		limpio = limpio.isEmpty() ? "archivo" : limpio;
		return limpio.length() > 100 ? limpio.substring(0, 100) : limpio;
	}

	/** Revisa cada archivo: hasta 5 MB y solo PDF, JPG, PNG o WEBP por su contenido real. */
	public static List<ArchivoListo> preparar(List<MultipartFile> archivos) {
		List<ArchivoListo> listos = new ArrayList<>();
		for (MultipartFile f : archivos) {
			String nombre = nombreSeguro(f.getOriginalFilename());
			if (f.getSize() > MAX_BYTES) {
				throw invalido(nombre + ": pesa más de 5 MB");
			}
			byte[] datos;
			try {
				datos = f.getBytes();
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
			String tipo = TipoArchivo.detectar(datos);
			if (tipo == null || datos.length == 0) {
				throw invalido(nombre + ": solo se aceptan PDF, JPG, PNG o WEBP");
			}
			listos.add(new ArchivoListo(nombre, tipo, datos));
		}
		return listos;
	}
}
