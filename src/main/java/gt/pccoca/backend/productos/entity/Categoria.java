package gt.pccoca.backend.productos.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import gt.pccoca.backend.shared.security.Rol;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Arrays;
import java.util.List;

/** Las tres líneas de producto. Librería y Varios son de Paola; Tecnología, de Oscar. */
public enum Categoria {

	LIBRERIA("libreria", "LIB", Rol.PAOLA),
	TECNOLOGIA("tecnologia", "TEC", Rol.OSCAR),
	VARIOS("varios", "VAR", Rol.PAOLA);

	private final String valor;
	private final String prefijo;
	private final Rol dueno;

	Categoria(String valor, String prefijo, Rol dueno) {
		this.valor = valor;
		this.prefijo = prefijo;
		this.dueno = dueno;
	}

	@JsonValue
	public String valor() {
		return valor;
	}

	/** Prefijo del código interno: LIB-0034. */
	public String prefijo() {
		return prefijo;
	}

	/** Quién la administra (Paola u Oscar). */
	public Rol dueno() {
		return dueno;
	}

	/** ¿Este rol administra esta categoría? */
	public boolean laAdministra(Rol rol) {
		return dueno == rol;
	}

	/** Las categorías que administra un rol (vacío para el empleado). */
	public static List<Categoria> de(Rol rol) {
		return Arrays.stream(values()).filter(c -> c.dueno == rol).toList();
	}

	@JsonCreator
	public static Categoria desde(String valor) {
		return Arrays.stream(values())
				.filter(c -> c.valor.equals(valor))
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException("Categoría desconocida"));
	}

	@Converter(autoApply = true)
	public static class ConvertidorBd implements AttributeConverter<Categoria, String> {

		@Override
		public String convertToDatabaseColumn(Categoria c) {
			return c == null ? null : c.valor;
		}

		@Override
		public Categoria convertToEntityAttribute(String valor) {
			return valor == null ? null : desde(valor);
		}
	}
}
