package gt.pccoca.backend.panel.dto;

import java.util.List;

/** Las más nuevas para la campanita, cuántas hay sin leer y cuántas hay en total. */
public record CampanitaResponse(List<NotificacionResponse> lista, int sinLeer, int total) {
}
