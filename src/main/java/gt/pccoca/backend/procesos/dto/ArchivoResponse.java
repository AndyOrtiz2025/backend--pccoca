package gt.pccoca.backend.procesos.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.procesos.entity.Archivo;
import java.time.Instant;
import java.util.UUID;

/**
 * Datos de un archivo (sin su contenido). {@code borrado}: ya no se puede descargar (pasaron 30
 * días desde que se entregó o descartó).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ArchivoResponse(UUID id, String nombre, String tipo, int tamano, Instant subido, String por,
		Boolean borrado) {

	public static ArchivoResponse deEntrada(Archivo a) {
		return new ArchivoResponse(a.getId(), a.getNombre(), a.getTipo(), a.getTamano(), null, null,
				a.getBorrado() == null ? null : Boolean.TRUE);
	}

	public static ArchivoResponse paraEntregar(Archivo a) {
		return new ArchivoResponse(a.getId(), a.getNombre(), a.getTipo(), a.getTamano(), a.getSubido(), a.getPor(),
				null);
	}
}
