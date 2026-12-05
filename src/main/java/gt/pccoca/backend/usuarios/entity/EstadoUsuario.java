package gt.pccoca.backend.usuarios.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Arrays;

/** activo: entra. inactivo: no entra, se puede reactivar. eliminado: no aparece y su usuario queda reservado. */
public enum EstadoUsuario {

	ACTIVO("activo"),
	INACTIVO("inactivo"),
	ELIMINADO("eliminado");

	private final String valor;

	EstadoUsuario(String valor) {
		this.valor = valor;
	}

	public String valor() {
		return valor;
	}

	public static EstadoUsuario de(String valor) {
		return Arrays.stream(values())
				.filter(e -> e.valor.equals(valor))
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException("Estado desconocido"));
	}

	@Converter(autoApply = true)
	public static class ConvertidorBd implements AttributeConverter<EstadoUsuario, String> {

		@Override
		public String convertToDatabaseColumn(EstadoUsuario estado) {
			return estado == null ? null : estado.valor;
		}

		@Override
		public EstadoUsuario convertToEntityAttribute(String valor) {
			return valor == null ? null : de(valor);
		}
	}
}
