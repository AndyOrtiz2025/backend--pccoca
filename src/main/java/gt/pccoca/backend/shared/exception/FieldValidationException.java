package gt.pccoca.backend.shared.exception;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Validación de un campo que no cabe en una anotación (ej. "el precio de mayoreo debe ser menor
 * que el normal"). Responde 400 con {@code fields}. El nombre del campo debe ser el mismo del
 * JSON de entrada (ej. {@code fraccionable.precioPaquete}).
 */
public class FieldValidationException extends RuntimeException {

	private final transient Map<String, String> fields;

	public FieldValidationException(Map<String, String> fields) {
		super(CodigosError.MSG_VALIDACION);
		this.fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
	}

	public static FieldValidationException of(String campo, String mensaje) {
		return new FieldValidationException(Map.of(campo, mensaje));
	}

	public Map<String, String> getFields() {
		return fields;
	}
}
