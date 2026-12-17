package gt.pccoca.backend.usuarios.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.productos.service.ImagenService;
import gt.pccoca.backend.shared.security.Rol;
import gt.pccoca.backend.usuarios.entity.Usuario;
import java.time.Instant;

/** Lo que se ve de una cuenta (nunca la contraseña). Igual a {@code UsuarioVista} del front. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record UsuarioVista(String usuario, String nombre, Rol rol, String correo, String telefono, boolean activo,
		Instant creado, Instant ultimoIngreso, String fotoUrl) {

	public static UsuarioVista de(Usuario u) {
		return new UsuarioVista(u.getUsuario(), u.getNombre(), u.getRol(), u.getCorreo(), u.getTelefono(),
				u.estaActivo(), u.getCreatedAt(), u.getUltimoIngreso(), ImagenService.url(u.getFotoId()));
	}
}
