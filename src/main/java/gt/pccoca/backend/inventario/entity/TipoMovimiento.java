package gt.pccoca.backend.inventario.entity;

import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Arrays;

/** Qué movió el stock (igual a TipoEventoHistorial del front). */
public enum TipoMovimiento {

	VENTA("venta"),
	FIADO("fiado"),
	COMPRA("compra"),
	MERMA("merma"),
	CONSUMO_INTERNO("consumo_interno"),
	ABRIR_PAQUETE("abrir_paquete"),
	REPOSICION("reposicion"),
	DEVOLUCION("devolucion"),
	CAMBIO("cambio");

	private final String valor;

	TipoMovimiento(String valor) {
		this.valor = valor;
	}

	@JsonValue
	public String valor() {
		return valor;
	}

	@Converter(autoApply = true)
	public static class ConvertidorBd implements AttributeConverter<TipoMovimiento, String> {

		@Override
		public String convertToDatabaseColumn(TipoMovimiento t) {
			return t == null ? null : t.valor;
		}

		@Override
		public TipoMovimiento convertToEntityAttribute(String valor) {
			return valor == null ? null
					: Arrays.stream(values()).filter(t -> t.valor.equals(valor)).findFirst().orElseThrow();
		}
	}
}
