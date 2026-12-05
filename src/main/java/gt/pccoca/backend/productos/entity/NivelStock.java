package gt.pccoca.backend.productos.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Arrays;

/** Semáforo: ok = alto (verde), bajo = medio (naranja), critico = bajo o agotado (rojo). */
public enum NivelStock {

	OK("ok"),
	BAJO("bajo"),
	CRITICO("critico");

	private final String valor;

	NivelStock(String valor) {
		this.valor = valor;
	}

	@JsonValue
	public String valor() {
		return valor;
	}

	@JsonCreator
	public static NivelStock desde(String valor) {
		return Arrays.stream(values()).filter(n -> n.valor.equals(valor)).findFirst()
				.orElseThrow(() -> new IllegalArgumentException("Nivel desconocido"));
	}

	/** Rojo con {@code bajo} o menos (o agotado); naranja con {@code medio} o menos; si no, verde. */
	public static NivelStock de(int disponible, int bajo, int medio) {
		if (disponible <= 0 || disponible <= bajo) {
			return CRITICO;
		}
		return disponible <= medio ? BAJO : OK;
	}
}
