package gt.pccoca.backend.pendientes.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.pendientes.entity.PagoCuenta;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** El pago como lo ve el front ({@code PagoCuenta}). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PagoResponse(UUID id, UUID cuentaId, Instant fecha, String tipo, BigDecimal monto, List<UUID> cargoIds,
		String nota, String registradoPor, BigDecimal saldoDespues) {

	public static PagoResponse de(PagoCuenta p, List<UUID> cargoIds) {
		return new PagoResponse(p.getId(), p.getCuentaId(), p.getFecha(), p.getTipo(), p.getMonto(), cargoIds,
				p.getNota(), p.getRegistradoPor(), p.getSaldoDespues());
	}
}
