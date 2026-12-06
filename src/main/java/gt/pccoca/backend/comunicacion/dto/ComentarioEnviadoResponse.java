package gt.pccoca.backend.comunicacion.dto;

import gt.pccoca.backend.comunicacion.entity.Comentario;
import java.time.Instant;
import java.util.UUID;

/** Un comentario en "Enviados" del empleado, con su estado: enviado, visto o entendido. */
public record ComentarioEnviadoResponse(UUID id, String para, String mensaje, Instant fecha, String estado) {

	public static ComentarioEnviadoResponse de(Comentario c) {
		return new ComentarioEnviadoResponse(c.getId(), c.getPara(), c.getMensaje(), c.getFecha(), c.estado());
	}
}
