package gt.pccoca.backend.clientes.dto;

import java.util.UUID;

/** Un dato del cliente. */
public record DatoResponse(UUID id, String nombre, String valor) {
}
