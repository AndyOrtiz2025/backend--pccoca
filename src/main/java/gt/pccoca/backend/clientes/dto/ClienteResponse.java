package gt.pccoca.backend.clientes.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** La ficha completa del cliente, sin las contraseñas. */
public record ClienteResponse(UUID id, String nombre, List<DatoResponse> datos, List<ContrasenaResponse> contrasenas,
		List<ArchivoClienteResponse> archivos, List<NotaClienteResponse> notas, boolean activo, Instant creado,
		Instant actualizado) {
}
