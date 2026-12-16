package gt.pccoca.backend.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Pantalla "¿Quién está viendo?": el perfil elegido, el usuario y la contraseña. */
public record LoginRequest(
		@NotNull(message = "Elige un perfil") String perfil,
		@NotBlank(message = "Escribe tu usuario") @Size(max = 50, message = "Máximo 50 caracteres") String usuario,
		@NotBlank(message = "Escribe tu contraseña") @Size(max = 72, message = "Máximo 72 caracteres") String password) {
}
