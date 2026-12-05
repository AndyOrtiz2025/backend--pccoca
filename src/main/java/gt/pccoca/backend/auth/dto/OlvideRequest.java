package gt.pccoca.backend.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record OlvideRequest(
		@NotBlank(message = "Escribe un correo válido") @Email(message = "Escribe un correo válido")
		@Size(max = 120, message = "Escribe un correo válido") String correo) {
}
