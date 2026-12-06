package gt.pccoca.backend.pendientes.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Resumen de Pendientes para Paola (solo lectura). */
public record ResumenPendientes(BigDecimal porCobrar, int cuentasConSaldo, BigDecimal fiadoMes, BigDecimal cobradoMes,
		List<Actividad> actividad) {

	/** Algo que registró un empleado: un cargo, un abono o un pago de cargos. */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Actividad(UUID id, Instant fecha, String tipo, UUID cuentaId, String cuenta, String por,
			String detalle, BigDecimal monto) {
	}
}
