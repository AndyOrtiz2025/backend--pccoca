package gt.pccoca.backend.shared.exception;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Instant;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Reemplaza la página de error de Spring Boot ({@code /error}): los errores que ocurren fuera de
 * los controladores (filtros, el servidor) también salen con el formato {@link ApiError} y un
 * mensaje genérico, nunca con la traza.
 */
@RestController
public class ApiErrorController implements ErrorController {

	private final Clock clock;

	public ApiErrorController(Clock clock) {
		this.clock = clock;
	}

	@RequestMapping("${server.error.path:/error}")
	public ResponseEntity<ApiError> error(HttpServletRequest req) {
		HttpStatus status = estado(req.getAttribute(RequestDispatcher.ERROR_STATUS_CODE));
		Object uri = req.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
		String[] codigoYMensaje = porEstado(status);
		return ResponseEntity.status(status).body(ApiError.of(status, codigoYMensaje[0], codigoYMensaje[1],
				uri instanceof String ruta ? ruta : req.getRequestURI(), null, Instant.now(clock)));
	}

	private static HttpStatus estado(Object codigo) {
		if (codigo instanceof Integer numero) {
			HttpStatus status = HttpStatus.resolve(numero);
			if (status != null) {
				return status;
			}
		}
		return HttpStatus.INTERNAL_SERVER_ERROR;
	}

	private static String[] porEstado(HttpStatus status) {
		return switch (status) {
			case BAD_REQUEST -> new String[] { CodigosError.REQUEST_ERROR, CodigosError.MSG_SOLICITUD };
			case UNAUTHORIZED -> new String[] { CodigosError.UNAUTHORIZED, CodigosError.MSG_SIN_SESION };
			case FORBIDDEN -> new String[] { CodigosError.ACCESS_DENIED, CodigosError.MSG_SIN_PERMISO };
			case NOT_FOUND -> new String[] { CodigosError.NOT_FOUND, CodigosError.MSG_NO_ENCONTRADO };
			case METHOD_NOT_ALLOWED -> new String[] { CodigosError.METHOD_NOT_ALLOWED, CodigosError.MSG_METODO };
			case CONTENT_TOO_LARGE -> new String[] { CodigosError.ARCHIVO_MUY_GRANDE, CodigosError.MSG_ARCHIVO_GRANDE };
			default -> status.is4xxClientError()
					? new String[] { CodigosError.REQUEST_ERROR, CodigosError.MSG_SOLICITUD }
					: new String[] { CodigosError.INTERNAL_ERROR, CodigosError.MSG_INTERNO };
		};
	}
}
