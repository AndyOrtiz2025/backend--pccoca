package gt.pccoca.backend.devoluciones.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Arrays;
import java.util.Optional;

/** Cómo viene lo devuelto: buen estado vuelve al stock; defectuoso se le reclama al proveedor. */
public enum EstadoDevuelto {

	BUEN_ESTADO("buen_estado"),
	DEFECTUOSO("defectuoso");

	private final String valor;

	EstadoDevuelto(String valor) {
		this.valor = valor;
	}

	@JsonValue
	public String valor() {
		return valor;
	}

	public static Optional<EstadoDevuelto> buscar(String valor) {
		return Arrays.stream(values()).filter(e -> e.valor.equals(valor)).findFirst();
	}

	@JsonCreator
	public static EstadoDevuelto desde(String valor) {
		return buscar(valor).orElseThrow(() -> new IllegalArgumentException("Estado desconocido"));
	}

	@Converter
	public static class ConvertidorBd implements AttributeConverter<EstadoDevuelto, String> {

		@Override
		public String convertToDatabaseColumn(EstadoDevuelto e) {
			return e == null ? null : e.valor;
		}

		@Override
		public EstadoDevuelto convertToEntityAttribute(String valor) {
			return valor == null ? null : desde(valor);
		}
	}
}
