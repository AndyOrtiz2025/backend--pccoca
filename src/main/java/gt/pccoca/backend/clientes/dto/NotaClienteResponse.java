package gt.pccoca.backend.clientes.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.UUID;

/** Una nota; {@code editada} si Paola la corrigió. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record NotaClienteResponse(UUID id, String texto, Instant fecha, Instant editada) {
}
