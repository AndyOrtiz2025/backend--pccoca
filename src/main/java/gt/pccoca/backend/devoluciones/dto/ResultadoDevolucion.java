package gt.pccoca.backend.devoluciones.dto;

import gt.pccoca.backend.productos.dto.ProductoVenta;
import java.util.List;

/** La devolución y los productos que cambiaron de stock, como los ve el empleado. */
public record ResultadoDevolucion(DevolucionResponse devolucion, List<ProductoVenta> productos) {
}
