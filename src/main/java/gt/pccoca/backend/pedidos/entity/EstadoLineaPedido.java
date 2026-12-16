package gt.pccoca.backend.pedidos.entity;

import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Arrays;

/**
 * Cómo está una línea del pedido: pendiente (se espera), completa (ya vino todo o ya no se espera
 * el resto), cancelada ("ya no se pide") o movida (lo que faltaba pasó a otro pedido).
 */
public enum EstadoLineaPedido {

	PENDIENTE("pendiente"),
	COMPLETA("completa"),
	CANCELADA("cancelada"),
	MOVIDA("movida");

	private final String valor;

	EstadoLineaPedido(String valor) {
		this.valor = valor;
	}

	@JsonValue
	public String valor() {
		return valor;
	}

	@Converter
	public static class ConvertidorBd implements AttributeConverter<EstadoLineaPedido, String> {

		@Override
		public String convertToDatabaseColumn(EstadoLineaPedido e) {
			return e == null ? null : e.valor;
		}

		@Override
		public EstadoLineaPedido convertToEntityAttribute(String valor) {
			return valor == null ? null
					: Arrays.stream(values()).filter(e -> e.valor.equals(valor)).findFirst().orElseThrow();
		}
	}
}
