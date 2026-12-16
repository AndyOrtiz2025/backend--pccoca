package gt.pccoca.backend.comunicacion.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.comunicacion.entity.Comentario;
import java.time.Instant;
import java.util.UUID;

/** Un comentario en la bandeja de Paola u Oscar. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ComentarioResponse(UUID id, String para, String deUsuario, String de, String mensaje, Instant fecha,
		Instant visto, Instant entendido) {

	public static ComentarioResponse de(Comentario c) {
		return new ComentarioResponse(c.getId(), c.getPara(), c.getDeUsuario(), c.getDe(), c.getMensaje(), c.getFecha(),
				c.getVisto(), c.getEntendido());
	}
}
