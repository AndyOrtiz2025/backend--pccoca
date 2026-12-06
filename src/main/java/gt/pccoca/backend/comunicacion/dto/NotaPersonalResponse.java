package gt.pccoca.backend.comunicacion.dto;

import gt.pccoca.backend.comunicacion.entity.NotaPersonal;
import java.time.Instant;
import java.util.UUID;

/** Una nota del block. */
public record NotaPersonalResponse(UUID id, String dueno, String titulo, String contenido, Instant creada,
		Instant editada) {

	public static NotaPersonalResponse de(NotaPersonal n) {
		return new NotaPersonalResponse(n.getId(), n.getDueno(), n.getTitulo(), n.getContenido(), n.getCreatedAt(),
				n.getEditada());
	}
}
