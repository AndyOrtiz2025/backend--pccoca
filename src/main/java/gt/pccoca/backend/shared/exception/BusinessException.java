package gt.pccoca.backend.shared.exception;

import org.springframework.http.HttpStatus;

/**
 * Error esperado del negocio. Su {@code message} se muestra tal cual al usuario, así que debe ir
 * en español claro (copiar los textos del frontend: las pruebas E2E los buscan).
 *
 * <ul>
 * <li>404: no existe o pertenece al otro admin (no se revela qué existe).</li>
 * <li>403: el rol nunca puede usar esa operación.</li>
 * <li>409: regla del negocio, con un código propio (ej. STOCK_INSUFICIENTE).</li>
 * </ul>
 */
public class BusinessException extends RuntimeException {

	private final HttpStatus status;
	private final String code;

	public BusinessException(HttpStatus status, String code, String message) {
		super(message);
		this.status = status;
		this.code = code;
	}

	public static BusinessException notFound() {
		return new BusinessException(HttpStatus.NOT_FOUND, CodigosError.NOT_FOUND,
				CodigosError.MSG_NO_ENCONTRADO);
	}

	public static BusinessException notFound(String message) {
		return new BusinessException(HttpStatus.NOT_FOUND, CodigosError.NOT_FOUND, message);
	}

	public static BusinessException badRequest(String code, String message) {
		return new BusinessException(HttpStatus.BAD_REQUEST, code, message);
	}

	public static BusinessException conflict(String code, String message) {
		return new BusinessException(HttpStatus.CONFLICT, code, message);
	}

	public static BusinessException forbidden() {
		return new BusinessException(HttpStatus.FORBIDDEN, CodigosError.ACCESS_DENIED,
				CodigosError.MSG_SIN_PERMISO);
	}

	public HttpStatus getStatus() {
		return status;
	}

	public String getCode() {
		return code;
	}
}
