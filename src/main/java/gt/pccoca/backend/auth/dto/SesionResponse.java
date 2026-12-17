package gt.pccoca.backend.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.productos.service.ImagenService;
import gt.pccoca.backend.shared.security.Rol;
import gt.pccoca.backend.shared.security.UsuarioActual;
import java.util.UUID;

/** La sesión actual, con el nombre y la foto al día. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SesionResponse(String usuario, String nombre, Rol rol, String fotoUrl) {

	public static SesionResponse de(UsuarioActual yo, UUID fotoId) {
		return new SesionResponse(yo.usuario(), yo.nombre(), yo.rol(), ImagenService.url(fotoId));
	}
}
