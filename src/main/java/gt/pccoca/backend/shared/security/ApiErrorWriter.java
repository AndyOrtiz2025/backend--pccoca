package gt.pccoca.backend.shared.security;

import gt.pccoca.backend.shared.exception.ApiError;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Escribe un {@link ApiError} directo en la respuesta. Lo usa la seguridad (401 y 403), que
 * responde antes de llegar a los controladores.
 */
@Component
public class ApiErrorWriter {

	private final JsonMapper jsonMapper;
	private final Clock clock;

	public ApiErrorWriter(JsonMapper jsonMapper, Clock clock) {
		this.jsonMapper = jsonMapper;
		this.clock = clock;
	}

	public void escribir(HttpServletRequest req, HttpServletResponse res, HttpStatus status, String code,
			String message) throws IOException {
		ApiError error = ApiError.of(status, code, message, req.getRequestURI(), null, Instant.now(clock));
		res.setStatus(status.value());
		res.setCharacterEncoding(StandardCharsets.UTF_8.name());
		res.setContentType(MediaType.APPLICATION_JSON_VALUE);
		jsonMapper.writeValue(res.getOutputStream(), error);
	}
}
