package gt.pccoca.backend.compras.service;

import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.money.Dinero;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.UUID;

/**
 * Revisiones de forma de compras y pedidos (lo mismo que valida el front con Zod), con sus
 * mensajes. Las reglas del negocio van en cada servicio.
 */
public final class Revisar {

	public static final String DATOS = "DATOS_INVALIDOS";
	public static final int MAX_CANTIDAD = 100_000;
	public static final BigDecimal MAX_DINERO = BigDecimal.valueOf(100_000);

	private Revisar() {
	}

	public static BusinessException invalido(String mensaje) {
		return BusinessException.badRequest(DATOS, mensaje);
	}

	/** El id si es un UUID; si no, el error que se diga (un id inventado no existe). */
	public static UUID id(String texto, BusinessException siNo) {
		try {
			if (texto != null && texto.length() == 36) {
				return UUID.fromString(texto);
			}
		} catch (IllegalArgumentException e) {
			// cae al error de abajo
		}
		throw siNo;
	}

	public static boolean esPresentacion(String valor) {
		return "unidad".equals(valor) || "paquete".equals(valor);
	}

	/** Cantidad de 0 (o 1) a 100,000. */
	public static int cantidad(Integer valor, int minimo) {
		if (valor == null) {
			throw invalido("Escribe la cantidad");
		}
		if (valor < minimo) {
			throw invalido(minimo > 0 ? "La cantidad debe ser mayor a 0" : "La cantidad no puede ser negativa");
		}
		if (valor > MAX_CANTIDAD) {
			throw invalido("Revisa la cantidad: máximo 100,000");
		}
		return valor;
	}

	/** Costo de 0 a 100,000 con centavos. */
	public static BigDecimal costo(BigDecimal valor) {
		if (valor == null) {
			throw invalido("Escribe el costo");
		}
		if (valor.signum() < 0) {
			throw invalido("El costo no puede ser negativo");
		}
		if (valor.compareTo(MAX_DINERO) > 0) {
			throw invalido("Revisa el costo");
		}
		if (valor.stripTrailingZeros().scale() > Dinero.DECIMALES) {
			throw invalido("Máximo 2 decimales");
		}
		return Dinero.redondear(valor);
	}

	/** Texto opcional: sin espacios de más, vacío = null; si pasa del máximo, error. */
	public static String opcional(String valor, int maximo) {
		if (valor == null || valor.isBlank()) {
			return null;
		}
		String limpio = valor.strip();
		if (limpio.length() > maximo) {
			throw invalido("Máximo " + maximo + " caracteres");
		}
		return limpio;
	}

	public static LocalDate fecha(String valor) {
		try {
			return LocalDate.parse(valor == null ? "" : valor);
		} catch (DateTimeParseException e) {
			throw invalido("Fecha no válida");
		}
	}
}
