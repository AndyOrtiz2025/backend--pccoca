package gt.pccoca.backend.pedidos.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Arrays;

/**
 * Estado del pedido, calculado de sus líneas: por llegar (nada ha llegado), llegó una parte,
 * recibido (ya no se espera nada y algo llegó) o cancelado (no se espera nada y nada llegó).
 */
public enum EstadoPedido {

	PENDIENTE("pendiente"),
	PARCIAL("parcial"),
	RECIBIDO("recibido"),
	CANCELADO("cancelado");

	private final String valor;

	EstadoPedido(String valor) {
		this.valor = valor;
	}

	@JsonValue
	public String valor() {
		return valor;
	}

	@JsonCreator
	public static EstadoPedido desde(String valor) {
		return Arrays.stream(values()).filter(e -> e.valor.equals(valor)).findFirst()
				.orElseThrow(() -> new IllegalArgumentException("Estado desconocido"));
	}

	public boolean abierto() {
		return this == PENDIENTE || this == PARCIAL;
	}
}
