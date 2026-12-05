package gt.pccoca.backend.shared.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Convierte cualquier error en un {@link ApiError}. Reglas:
 * <ul>
 * <li>400 y 409: el mensaje se muestra al usuario tal cual.</li>
 * <li>5xx: mensaje genérico. La causa solo va al log, nunca a la respuesta (ni trazas, ni SQL,
 * ni nombres de clases o restricciones).</li>
 * </ul>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	/** Código de PostgreSQL para "valor duplicado" en una restricción única. */
	private static final String SQLSTATE_UNIQUE = "23505";

	private final Clock clock;

	public GlobalExceptionHandler(Clock clock) {
		this.clock = clock;
	}

	@ExceptionHandler(BusinessException.class)
	ResponseEntity<ApiError> negocio(BusinessException ex, HttpServletRequest req) {
		return responder(ex.getStatus(), ex.getCode(), ex.getMessage(), req, null);
	}

	@ExceptionHandler(FieldValidationException.class)
	ResponseEntity<ApiError> campo(FieldValidationException ex, HttpServletRequest req) {
		return validacion(ex.getFields(), req);
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	ResponseEntity<ApiError> cuerpoInvalido(MethodArgumentNotValidException ex, HttpServletRequest req) {
		Map<String, String> campos = new LinkedHashMap<>();
		for (FieldError error : ex.getBindingResult().getFieldErrors()) {
			campos.putIfAbsent(error.getField(), mensaje(error.getDefaultMessage()));
		}
		ex.getBindingResult().getGlobalErrors()
				.forEach(error -> campos.putIfAbsent(error.getObjectName(), mensaje(error.getDefaultMessage())));
		return validacion(campos, req);
	}

	@ExceptionHandler(HandlerMethodValidationException.class)
	ResponseEntity<ApiError> parametrosInvalidos(HandlerMethodValidationException ex, HttpServletRequest req) {
		Map<String, String> campos = new LinkedHashMap<>();
		ex.getParameterValidationResults().forEach(resultado -> {
			String nombre = resultado.getMethodParameter().getParameterName();
			resultado.getResolvableErrors().forEach(error -> campos.putIfAbsent(
					nombre == null ? "parametro" : nombre, mensaje(error.getDefaultMessage())));
		});
		return validacion(campos, req);
	}

	@ExceptionHandler(ConstraintViolationException.class)
	ResponseEntity<ApiError> restriccion(ConstraintViolationException ex, HttpServletRequest req) {
		Map<String, String> campos = new LinkedHashMap<>();
		for (ConstraintViolation<?> violacion : ex.getConstraintViolations()) {
			campos.putIfAbsent(ultimoNodo(violacion.getPropertyPath()), mensaje(violacion.getMessage()));
		}
		return validacion(campos, req);
	}

	@ExceptionHandler({ HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
			MissingServletRequestParameterException.class, MissingServletRequestPartException.class,
			MissingRequestHeaderException.class })
	ResponseEntity<ApiError> solicitudIlegible(Exception ex, HttpServletRequest req) {
		log.debug("Solicitud ilegible en {}: {}", limpiar(req.getRequestURI()), limpiar(ex.getMessage()));
		return responder(HttpStatus.BAD_REQUEST, CodigosError.REQUEST_ERROR, CodigosError.MSG_SOLICITUD, req, null);
	}

	@ExceptionHandler(AuthenticationException.class)
	ResponseEntity<ApiError> sinSesion(HttpServletRequest req) {
		return responder(HttpStatus.UNAUTHORIZED, CodigosError.UNAUTHORIZED, CodigosError.MSG_SIN_SESION, req, null);
	}

	@ExceptionHandler(AccessDeniedException.class)
	ResponseEntity<ApiError> sinPermiso(HttpServletRequest req) {
		return responder(HttpStatus.FORBIDDEN, CodigosError.ACCESS_DENIED, CodigosError.MSG_SIN_PERMISO, req, null);
	}

	@ExceptionHandler(NoResourceFoundException.class)
	ResponseEntity<ApiError> noExiste(HttpServletRequest req) {
		return responder(HttpStatus.NOT_FOUND, CodigosError.NOT_FOUND, CodigosError.MSG_NO_ENCONTRADO, req, null);
	}

	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	ResponseEntity<ApiError> metodo(HttpServletRequest req) {
		return responder(HttpStatus.METHOD_NOT_ALLOWED, CodigosError.METHOD_NOT_ALLOWED, CodigosError.MSG_METODO,
				req, null);
	}

	@ExceptionHandler(HttpMediaTypeNotSupportedException.class)
	ResponseEntity<ApiError> tipoContenido(HttpServletRequest req) {
		return responder(HttpStatus.UNSUPPORTED_MEDIA_TYPE, CodigosError.UNSUPPORTED_MEDIA_TYPE,
				CodigosError.MSG_TIPO_CONTENIDO, req, null);
	}

	@ExceptionHandler(MaxUploadSizeExceededException.class)
	ResponseEntity<ApiError> archivoGrande(HttpServletRequest req) {
		return responder(HttpStatus.CONTENT_TOO_LARGE, CodigosError.ARCHIVO_MUY_GRANDE,
				CodigosError.MSG_ARCHIVO_GRANDE, req, null);
	}

	/**
	 * La base rechazó el cambio (última red de seguridad: únicos, CHECK de stock >= 0…). Un
	 * duplicado por carrera es DUPLICATE_RESOURCE; lo demás, un 409 genérico. Nunca se revela el
	 * nombre de la restricción.
	 */
	@ExceptionHandler(DataIntegrityViolationException.class)
	ResponseEntity<ApiError> integridad(DataIntegrityViolationException ex, HttpServletRequest req) {
		log.warn("La base rechazó un cambio en {}: {}", limpiar(req.getRequestURI()),
				limpiar(ex.getMostSpecificCause().getMessage()));
		if (SQLSTATE_UNIQUE.equals(sqlState(ex))) {
			return responder(HttpStatus.CONFLICT, CodigosError.DUPLICATE_RESOURCE, CodigosError.MSG_DUPLICADO, req,
					null);
		}
		return responder(HttpStatus.CONFLICT, CodigosError.CONFLICT, CodigosError.MSG_CONFLICTO, req, null);
	}

	@ExceptionHandler(Exception.class)
	ResponseEntity<ApiError> inesperado(Exception ex, HttpServletRequest req) {
		log.error("Error inesperado en {} {}", limpiar(req.getMethod()), limpiar(req.getRequestURI()), ex);
		return responder(HttpStatus.INTERNAL_SERVER_ERROR, CodigosError.INTERNAL_ERROR, CodigosError.MSG_INTERNO, req,
				null);
	}

	private ResponseEntity<ApiError> validacion(Map<String, String> campos, HttpServletRequest req) {
		return responder(HttpStatus.BAD_REQUEST, CodigosError.VALIDATION_ERROR, CodigosError.MSG_VALIDACION, req,
				campos);
	}

	private ResponseEntity<ApiError> responder(HttpStatus status, String code, String message,
			HttpServletRequest req, Map<String, String> campos) {
		return ResponseEntity.status(status)
				.body(ApiError.of(status, code, message, req.getRequestURI(), campos, Instant.now(clock)));
	}

	/** Quita saltos de línea de lo que escribe el usuario antes de ponerlo en el log. */
	static String limpiar(String texto) {
		return texto == null ? null : texto.replace('\n', '_').replace('\r', '_');
	}

	private static String mensaje(String texto) {
		return texto == null || texto.isBlank() ? CodigosError.MSG_VALIDACION : texto;
	}

	private static String ultimoNodo(Path ruta) {
		String nombre = "campo";
		for (Path.Node nodo : ruta) {
			if (nodo.getName() != null) {
				nombre = nodo.getName();
			}
		}
		return nombre;
	}

	private static String sqlState(Throwable ex) {
		for (Throwable t = ex; t != null; t = t.getCause()) {
			if (t instanceof SQLException sql && sql.getSQLState() != null) {
				return sql.getSQLState();
			}
		}
		return null;
	}
}
