package gt.pccoca.backend.compras.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.productos.entity.Presentacion;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * "Cambió de Q__ a Q__": producto cuyo costo cambió con la compra, con la ganancia que queda con
 * el precio actual (negativa = vende bajo el costo).
 *
 * @param anteriores unidades que quedan de compras anteriores; si hay, el precio nuevo se puede
 *        programar para cuando se acaben
 * @param programado precio ya programado para esa presentación
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AvisoCosto(UUID productoId, String nombre, Presentacion presentacion, BigDecimal antes, BigDecimal ahora,
		BigDecimal precio, BigDecimal ganancia, int porcentaje, Integer anteriores, BigDecimal programado) {
}
