package gt.pccoca.backend.proveedores.dto;

import gt.pccoca.backend.compras.dto.CompraResponse;
import gt.pccoca.backend.compras.dto.ReclamoResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Detalle del proveedor (igual a {@code DetalleProveedor} del front), con las compras, reclamos y
 * pedidos de quien lo pide.
 */
public record DetalleProveedor(ResumenProveedor proveedor, List<CompraResponse> compras, List<ReclamoResponse> reclamos,
		int comprasAnio, int productosQueSurte, List<PedidoAbierto> pedidosAbiertos,
		List<ProductoDeProveedor> productos) {

	public record PedidoAbierto(UUID id, String numero, Instant fecha, int porLlegar) {
	}
}
