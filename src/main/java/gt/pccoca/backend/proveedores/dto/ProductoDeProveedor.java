package gt.pccoca.backend.proveedores.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.productos.entity.NivelStock;
import gt.pccoca.backend.productos.entity.Presentacion;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Un producto que se le compra a un proveedor (igual a {@code ProductoDeProveedor} del front). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProductoDeProveedor(UUID productoId, String nombre, String codigo, Presentacion presentacion,
		String nombrePaquete, BigDecimal costo, Instant fecha, NivelStock nivel, boolean agotado, List<Otro> otros) {

	/** Lo que cobró otro proveedor la última vez (misma presentación). */
	public record Otro(UUID proveedorId, String proveedor, BigDecimal costo, Instant fecha) {
	}
}
