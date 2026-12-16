package gt.pccoca.backend.catalogos.service;

import gt.pccoca.backend.catalogos.dto.PrecioRequest;
import gt.pccoca.backend.catalogos.entity.Precio;
import gt.pccoca.backend.shared.Textos;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.money.Dinero;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Revisiones de los catálogos, con los mismos mensajes que el front (tramite.schema.ts). */
final class ReglasCatalogo {

	static final BigDecimal MAX = BigDecimal.valueOf(100_000);

	private ReglasCatalogo() {
	}

	static BusinessException invalido(String mensaje) {
		return BusinessException.badRequest("DATOS_INVALIDOS", mensaje);
	}

	static BusinessException conflicto(String mensaje) {
		return BusinessException.conflict("CATALOGO_NO_VALIDO", mensaje);
	}

	/** "Limpieza  de LAPTOP" es el mismo nombre que "limpieza de laptop". */
	static String clave(String texto) {
		return Textos.normalizar(texto);
	}

	/** Texto obligatorio: sin espacios de más, entre {@code min} y {@code max} caracteres. */
	static String texto(String valor, int min, int max, String siFalta) {
		String limpio = valor == null ? "" : valor.strip();
		if (limpio.length() < min) {
			throw invalido(siFalta);
		}
		if (limpio.length() > max) {
			throw invalido("Máximo " + max + " caracteres");
		}
		return limpio;
	}

	static String opcional(String valor, int max) {
		if (valor == null || valor.isBlank()) {
			return null;
		}
		return texto(valor, 0, max, "");
	}

	static BigDecimal dinero(BigDecimal valor, String que) {
		if (valor == null) {
			throw invalido("Escribe " + que);
		}
		if (valor.signum() <= 0) {
			throw invalido(Character.toUpperCase(que.charAt(0)) + que.substring(1) + " debe ser mayor a 0");
		}
		if (valor.compareTo(MAX) > 0) {
			throw invalido("Revisa " + que);
		}
		if (valor.stripTrailingZeros().scale() > Dinero.DECIMALES) {
			throw invalido("Máximo 2 decimales");
		}
		return Dinero.redondear(valor);
	}

	/** Fijo, rango ("según vehículo") o pendiente; con la nota del formulario. */
	static Precio precio(PrecioRequest p, String nota) {
		String n = opcional(nota, 160);
		String tipo = p == null ? null : p.tipo();
		if ("pendiente".equals(tipo)) {
			return new Precio(null, null, n);
		}
		if ("fijo".equals(tipo)) {
			return new Precio(dinero(p.monto(), "el precio"), null, n);
		}
		if ("rango".equals(tipo)) {
			BigDecimal min = dinero(p.monto(), "el precio mínimo");
			BigDecimal max = dinero(p.montoMax(), "el precio máximo");
			if (max.compareTo(min) <= 0) {
				throw invalido("El máximo debe ser mayor al mínimo");
			}
			return new Precio(min, max, n);
		}
		throw invalido("Elige el tipo de precio");
	}

	/** Si el texto es un id válido; si no, el error indicado (un id inventado no existe). */
	static UUID id(String texto, BusinessException siNo) {
		try {
			if (texto != null) {
				return UUID.fromString(texto);
			}
		} catch (IllegalArgumentException e) {
			// cae al error
		}
		throw siNo;
	}

	/** Sin repetidos (sin importar mayúsculas). */
	static boolean hayRepetidos(List<String> textos) {
		return textos.stream().map(t -> t.toLowerCase(Locale.ROOT)).distinct().count() != textos.size();
	}
}
