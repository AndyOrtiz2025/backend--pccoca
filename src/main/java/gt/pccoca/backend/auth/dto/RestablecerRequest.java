package gt.pccoca.backend.auth.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Nueva contraseña desde el enlace del correo. {@code confirmar} es opcional (el BFF ya la revisó). */
public record RestablecerRequest(
		@NotNull(message = "El enlace no es válido")
		@Pattern(regexp = "^[A-Za-z0-9_-]{40,60}$", message = "El enlace no es válido") String token,
		String nueva,
		String confirmar) {
}
