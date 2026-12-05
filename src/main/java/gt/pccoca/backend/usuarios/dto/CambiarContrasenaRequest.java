package gt.pccoca.backend.usuarios.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Cambiar mi contraseña estando dentro: pide la actual. */
public record CambiarContrasenaRequest(
		@NotBlank(message = "Escribe tu contraseña actual") @Size(max = 72, message = "Máximo 72 caracteres") String actual,
		String nueva,
		String confirmar) {
}
