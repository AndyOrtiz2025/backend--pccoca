package gt.pccoca.backend.clientes.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Fila de la lista de clientes. */
public record ResumenClienteResponse(UUID id, String nombre, List<DatoResponse> datos, long contrasenas, long archivos,
		boolean activo, Instant actualizado) {
}
