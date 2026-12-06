package gt.pccoca.backend.pendientes.dto;

import java.math.BigDecimal;
import java.util.List;

/** Todo lo de una cuenta, para el detalle y el estado de cuenta. */
public record DetalleCuenta(CuentaResponse cuenta, List<CargoResponse> cargos, List<PagoResponse> pagos,
		BigDecimal totalCargos, BigDecimal totalPagado, BigDecimal saldo) {
}
