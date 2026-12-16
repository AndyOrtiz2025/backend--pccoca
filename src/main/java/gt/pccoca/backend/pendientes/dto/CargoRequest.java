package gt.pccoca.backend.pendientes.dto;

import java.math.BigDecimal;

/**
 * Agregar o corregir un cargo.
 *
 * @param tipo producto (precio del servidor, descuenta stock) o libre (descripción y precio a mano)
 * @param productoId solo al agregar uno de producto (al corregir, el producto no cambia)
 */
public record CargoRequest(String tipo, String productoId, Integer cantidad, String descripcion,
		BigDecimal precioUnitario, String llevadoPor, String nota) {
}
