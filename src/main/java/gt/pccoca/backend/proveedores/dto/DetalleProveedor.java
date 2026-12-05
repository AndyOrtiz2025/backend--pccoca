package gt.pccoca.backend.proveedores.dto;

import java.util.List;
import java.util.UUID;
import java.time.Instant;

/**
 * Detalle del proveedor (igual a {@code DetalleProveedor} del front). Compras, reclamos y
 * pedidos llegan en el PR de compras y pedidos: mientras tanto van vacíos.
 */
public record DetalleProveedor(ResumenProveedor proveedor, List<Object> compras, List<Object> reclamos,
		int comprasAnio, int productosQueSurte, List<PedidoAbierto> pedidosAbiertos,
		List<ProductoDeProveedor> productos) {

	public record PedidoAbierto(UUID id, String numero, Instant fecha, int porLlegar) {
	}
}
