package gt.pccoca.backend.pedidos.dto;

import java.time.Instant;
import java.util.UUID;

/** Lo que falta de un pedido anterior a ese proveedor (para pasarlo a un pedido nuevo). */
public record PendienteAnterior(UUID pedidoId, String numero, Instant fecha, PedidoResponse.Linea linea) {
}
