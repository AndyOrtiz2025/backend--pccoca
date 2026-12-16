package gt.pccoca.backend.pendientes.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.pendientes.entity.Cargo;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** El cargo como lo ve el front ({@code Cargo}). Sin costo. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CargoResponse(UUID id, UUID cuentaId, Instant fecha, UUID productoId, String descripcion, int cantidad,
		BigDecimal precioUnitario, String llevadoPor, String nota, String registradoPor, UUID pagoId, Editado editado) {

	public record Editado(String por, Instant fecha) {
	}

	public static CargoResponse de(Cargo c) {
		return new CargoResponse(c.getId(), c.getCuentaId(), c.getFecha(), c.getProductoId(), c.getDescripcion(),
				c.getCantidad(), c.getPrecioUnitario(), c.getLlevadoPor(), c.getNota(), c.getRegistradoPor(), c.getPagoId(),
				c.getEditadoPor() == null ? null : new Editado(c.getEditadoPor(), c.getEditadoFecha()));
	}
}
