package gt.pccoca.backend.pedidos.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Revisar paquete: lo que vino de cada línea. Las que no se mandan siguen pendientes; las de
 * {@code cancelar} ya no se piden.
 */
public record RecibirPedidoRequest(String fecha, String factura, List<Linea> lineas, List<String> cancelar) {

	/**
	 * @param productoId producto nuevo: el que se acaba de crear al llegar
	 * @param noEsperarResto vino menos de lo pedido y ya no se espera el resto
	 */
	public record Linea(String lineaId, String productoId, String presentacion, Integer buenas, Integer danadas,
			BigDecimal costoUnitario, String motivoDano, Boolean noEsperarResto) {
	}
}
