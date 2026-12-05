package gt.pccoca.backend.shared.security;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Arrays;

/** Los tres roles fijos del sistema. En JSON y en la base van en minúsculas: "empleado". */
public enum Rol {

	EMPLEADO("empleado"),
	PAOLA("paola"),
	OSCAR("oscar");

	private final String valor;

	Rol(String valor) {
		this.valor = valor;
	}

	@JsonValue
	public String valor() {
		return valor;
	}

	/** Autoridad de Spring Security: ROLE_EMPLEADO, ROLE_PAOLA, ROLE_OSCAR. */
	public String autoridad() {
		return "ROLE_" + name();
	}

	public boolean esAdmin() {
		return this == PAOLA || this == OSCAR;
	}

	@JsonCreator
	public static Rol de(String valor) {
		return Arrays.stream(values())
				.filter(r -> r.valor.equals(valor))
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException("Rol desconocido"));
	}

	/** Guarda el rol en la base como texto en minúsculas. */
	@Converter(autoApply = true)
	public static class ConvertidorBd implements AttributeConverter<Rol, String> {

		@Override
		public String convertToDatabaseColumn(Rol rol) {
			return rol == null ? null : rol.valor;
		}

		@Override
		public Rol convertToEntityAttribute(String valor) {
			return valor == null ? null : de(valor);
		}
	}
}
