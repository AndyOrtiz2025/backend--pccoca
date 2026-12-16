package gt.pccoca.backend.panel.dto;

import java.util.List;

/**
 * Cuáles marcar como leídas o eliminar: {@code ids}, o {@code todas} (al marcar: todas las sin leer;
 * al eliminar: todas las leídas).
 */
public record NotificacionesRequest(List<String> ids, Boolean todas) {
}
