package gt.pccoca.backend.procesos.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.procesos.entity.NotaProceso;
import java.time.Instant;
import java.util.UUID;

/** Nota del proceso. {@code usuario}: quién la escribió (solo esa persona la puede editar). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record NotaResponse(UUID id, String autor, String usuario, Instant fecha, String texto, Boolean delMostrador,
		Instant editada) {

	public static NotaResponse de(NotaProceso n) {
		return new NotaResponse(n.getId(), n.getAutor(), n.getUsuario(), n.getFecha(), n.getTexto(),
				n.isDelMostrador() ? Boolean.TRUE : null, n.getEditada());
	}
}
