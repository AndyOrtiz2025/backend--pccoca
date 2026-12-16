package gt.pccoca.backend.comunicacion.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.UUID;

/**
 * Un recordatorio con la fecha de la vez actual ya calculada. {@code llego}: ya se puede marcar
 * "Hecho"; {@code toca}: está avisando (llegó y no está pospuesto).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record RecordatorioResponse(UUID id, String dueno, String titulo, String nota, UUID clienteId, String inicio,
		RepeticionDto repetir, int insistirHoras, int vez, Instant pospuestoHasta, Terminado terminado,
		Instant ultimoHecho, Instant creado, Instant actualizado, Instant proxima, boolean llego, boolean toca,
		String clienteNombre) {

	/** Cuándo y por qué ya no avisa: "hecho" (era de una vez) o "terminado". */
	public record Terminado(Instant fecha, String motivo) {
	}
}
