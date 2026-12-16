package gt.pccoca.backend.usuarios.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Paola u Oscar editan su perfil. */
public record PerfilRequest(
		String nombre,
		@NotBlank(message = "Escribe un correo válido") @Email(message = "Escribe un correo válido")
		@Size(max = 120, message = "Escribe un correo válido") String correo,
		String telefono) {
}
