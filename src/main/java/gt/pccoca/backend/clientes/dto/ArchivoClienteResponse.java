package gt.pccoca.backend.clientes.dto;

import java.time.Instant;
import java.util.UUID;

/** Un archivo de la ficha (sin su contenido; se baja por /archivos/{id}). */
public record ArchivoClienteResponse(UUID id, String nombre, String tipo, int tamano, Instant subido) {
}
