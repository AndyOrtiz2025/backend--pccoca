package gt.pccoca.backend.pedidos.dto;

import gt.pccoca.backend.pedidos.entity.EstadoPedido;

/** Cómo quedó el pedido (al cerrarlo). */
public record EstadoRespuesta(EstadoPedido estado) {
}
