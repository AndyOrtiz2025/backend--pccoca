package gt.pccoca.backend.auth.dto;

import gt.pccoca.backend.shared.security.Rol;
import gt.pccoca.backend.shared.security.UsuarioActual;

/** La sesión actual, con el nombre al día. */
public record SesionResponse(String usuario, String nombre, Rol rol) {

	public static SesionResponse de(UsuarioActual yo) {
		return new SesionResponse(yo.usuario(), yo.nombre(), yo.rol());
	}
}
