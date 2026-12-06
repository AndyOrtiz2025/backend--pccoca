package gt.pccoca.backend.clientes.dto;

/** Nueva contraseña o cambio; al editar, sin {@code contrasena} se queda la que estaba. */
public record ContrasenaRequest(String servicio, String usuario, String contrasena, String nota) {
}
