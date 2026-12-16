package gt.pccoca.backend.clientes.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.UUID;

/** Una contraseña sin la contraseña: esa solo se pide con "Mostrar". */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ContrasenaResponse(UUID id, String servicio, String usuario, String nota, Instant actualizada) {
}
