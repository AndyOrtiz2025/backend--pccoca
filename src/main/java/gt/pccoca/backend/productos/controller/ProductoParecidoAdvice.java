package gt.pccoca.backend.productos.controller;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.productos.dto.ProductoParecido;
import gt.pccoca.backend.productos.service.ProductoService.ProductoParecidoException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * El 409 de "nombre igual o parecido" trae además la lista {@code parecidos}, para que el front
 * pregunte "¿es el mismo producto?". Va antes que el manejador general de errores.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ProductoParecidoAdvice {

	private final Clock clock;

	public ProductoParecidoAdvice(Clock clock) {
		this.clock = clock;
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record ErrorConParecidos(int status, String error, String code, String message, String path,
			Instant timestamp, List<ProductoParecido> parecidos) {
	}

	@ExceptionHandler(ProductoParecidoException.class)
	ResponseEntity<ErrorConParecidos> parecidos(ProductoParecidoException ex, HttpServletRequest req) {
		HttpStatus status = HttpStatus.CONFLICT;
		return ResponseEntity.status(status).body(new ErrorConParecidos(status.value(), status.getReasonPhrase(),
				ex.getCode(), ex.getMessage(), req.getRequestURI(), Instant.now(clock), ex.getParecidos()));
	}
}
