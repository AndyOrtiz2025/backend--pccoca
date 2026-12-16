package gt.pccoca.backend.productos.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Arrays;

/** Cómo se vende: por unidad suelta o por paquete (caja, bolsa, rollo…) cerrado. */
public enum Presentacion {

	UNIDAD("unidad"),
	PAQUETE("paquete");

	private final String valor;

	Presentacion(String valor) {
		this.valor = valor;
	}

	@JsonValue
	public String valor() {
		return valor;
	}

	@JsonCreator
	public static Presentacion desde(String valor) {
		return Arrays.stream(values())
				.filter(p -> p.valor.equals(valor))
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException("Presentación desconocida"));
	}
}
