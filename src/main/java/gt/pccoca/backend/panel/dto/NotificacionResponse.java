package gt.pccoca.backend.panel.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;

/** Un aviso de la campanita. {@code href}: a qué pantalla lleva (sin eso solo se marca leído). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record NotificacionResponse(String id, String tipo, String titulo, String detalle, Instant fecha, String href,
		boolean leida) {
}
