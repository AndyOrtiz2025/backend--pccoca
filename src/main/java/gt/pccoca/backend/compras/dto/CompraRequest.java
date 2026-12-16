package gt.pccoca.backend.compras.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Registrar compra: el costo lo pone Paola u Oscar (es lo que pagaron); el stock lo suma el
 * servidor.
 *
 * @param fecha día de recepción (AAAA-MM-DD); la hora la pone el servidor
 */
public record CompraRequest(String proveedorId, String fecha, String factura, List<Linea> lineas) {

	/**
	 * @param cantidad lo que llegó bueno (entra al stock)
	 * @param danadas lo que llegó dañado (queda como reclamo)
	 * @param costoUnitario de una unidad o de una caja, según la presentación
	 */
	public record Linea(String productoId, String presentacion, Integer cantidad, Integer danadas,
			BigDecimal costoUnitario, String motivoDano) {
	}
}
