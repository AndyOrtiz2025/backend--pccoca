package gt.pccoca.backend.ventas.dto;

import gt.pccoca.backend.productos.dto.ProductoVenta;
import java.util.List;

/**
 * Lo que responde confirmar el carrito.
 *
 * @param comprobante null si el carrito solo tenía consumo interno o merma (no generan comprobante)
 * @param productos los productos afectados, ya con el semáforo actualizado (vista Empleado)
 */
public record ResultadoVenta(ComprobanteResponse comprobante, int consumos, int mermas, List<ProductoVenta> productos) {
}
