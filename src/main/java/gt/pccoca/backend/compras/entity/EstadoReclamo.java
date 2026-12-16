package gt.pccoca.backend.compras.entity;

import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Arrays;
import java.util.Optional;

/** Pendiente, o cómo se resolvió: nos repusieron, nos devolvieron el dinero o se perdió. */
public enum EstadoReclamo {

	PENDIENTE("pendiente"),
	REPUESTO("repuesto"),
	REEMBOLSADO("reembolsado"),
	PERDIDA("perdida");

	private final String valor;

	EstadoReclamo(String valor) {
		this.valor = valor;
	}

	@JsonValue
	public String valor() {
		return valor;
	}

	public static Optional<EstadoReclamo> desde(String valor) {
		return Arrays.stream(values()).filter(e -> e.valor.equals(valor)).findFirst();
	}

	@Converter
	public static class ConvertidorBd implements AttributeConverter<EstadoReclamo, String> {

		@Override
		public String convertToDatabaseColumn(EstadoReclamo e) {
			return e == null ? null : e.valor;
		}

		@Override
		public EstadoReclamo convertToEntityAttribute(String valor) {
			return valor == null ? null : desde(valor).orElseThrow();
		}
	}
}
