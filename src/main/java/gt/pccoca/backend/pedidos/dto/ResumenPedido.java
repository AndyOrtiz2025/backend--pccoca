package gt.pccoca.backend.pedidos.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.pedidos.entity.EstadoPedido;
import java.time.Instant;
import java.util.UUID;

/**
 * Una fila de la lista de pedidos.
 *
 * @param productos pedidos (sin contar los que se pasaron a otro pedido)
 * @param porLlegar productos que todavía se esperan
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ResumenPedido(UUID id, String numero, UUID proveedorId, String proveedor, Instant fecha, String creadoPor,
		EstadoPedido estado, int productos, int porLlegar, Instant ultimaRecepcion) {
}
