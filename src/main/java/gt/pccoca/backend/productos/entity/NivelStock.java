package gt.pccoca.backend.productos.entity;

import com.fasterxml.jackson.annotation.JsonValue;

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

	/** Rojo con {@code bajo} o menos (o agotado); naranja con {@code medio} o menos; si no, verde. */
	public static NivelStock de(int disponible, int bajo, int medio) {
		if (disponible <= 0 || disponible <= bajo) {
			return CRITICO;
		}
		return disponible <= medio ? BAJO : OK;
	}
}
