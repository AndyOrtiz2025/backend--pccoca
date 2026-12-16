package gt.pccoca.backend.shared.exception;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * Cuerpo de todas las respuestas de error (mismo formato que OmniRetail). Los campos en null se
 * omiten. El frontend usa {@code message}, {@code code} y el primer campo de {@code fields}.
 *
 * <p>{@code message} se muestra tal cual al usuario: en español y sin detalles internos.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(
		int status,
		String error,
		String code,
		String message,
		String path,
		Map<String, String> fields,
		Instant timestamp) {

	public static ApiError of(HttpStatus status, String code, String message, String path,
			Map<String, String> fields, Instant timestamp) {
		return new ApiError(status.value(), status.getReasonPhrase(), code, message, path,
				fields == null || fields.isEmpty() ? null : fields, timestamp);
	}
}
