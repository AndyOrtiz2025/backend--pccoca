package gt.pccoca.backend.compras.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.compras.entity.EstadoReclamo;
import gt.pccoca.backend.compras.entity.Reclamo;
import gt.pccoca.backend.productos.entity.Presentacion;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * El reclamo como lo ve el front ({@code Reclamo}; en el detalle del proveedor también el nombre
 * del producto y la factura: {@code ReclamoDetallado}).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ReclamoResponse(UUID id, UUID proveedorId, UUID compraId, UUID devolucionId, UUID productoId,
		Presentacion presentacion, int cantidad, BigDecimal costoUnitario, String motivo, Instant fecha,
		EstadoReclamo estado, Resolucion resolucion, String nombre, String nombrePaquete, String factura) {

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Resolucion(Instant fecha, String por, BigDecimal monto, String nota) {
	}

	public static ReclamoResponse de(Reclamo r) {
		return de(r, null, null, null);
	}

	public static ReclamoResponse de(Reclamo r, String nombre, String nombrePaquete, String factura) {
		Resolucion resolucion = r.getResueltoFecha() == null ? null
				: new Resolucion(r.getResueltoFecha(), r.getResueltoPor(), r.getMonto(), r.getNota());
		return new ReclamoResponse(r.getId(), r.getProveedorId(), r.getCompraId(), r.getDevolucionId(), r.getProductoId(),
				r.getPresentacion(), r.getCantidad(), r.getCostoUnitario(), r.getMotivo(), r.getFecha(), r.getEstado(),
				resolucion, nombre, nombrePaquete, factura);
	}
}
