package gt.pccoca.backend.procesos.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;

/** Tarjeta SAT del cliente: se guarda cifrada. {@code fecha} y {@code por} los pone el servidor. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TarjetaSatDto(String nombre, String nit, String contrasenaAgencia, String correo,
		String contrasenaCorreo, Instant fecha, String por) {
}
