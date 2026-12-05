package gt.pccoca.backend.pedidos.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.compras.dto.AvisoCosto;
import gt.pccoca.backend.pedidos.entity.EstadoPedido;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Lo que responde revisar el paquete: la compra (si vino algo), avisos de costo y el nuevo estado. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ResultadoRecepcion(Compra compra, List<AvisoCosto> avisos, int reclamos, EstadoPedido estado) {

	public record Compra(UUID id, BigDecimal total) {
	}
}
