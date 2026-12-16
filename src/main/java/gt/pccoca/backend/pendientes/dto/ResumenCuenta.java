package gt.pccoca.backend.pendientes.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Fila de la lista de cuentas.
 *
 * @param diasDebiendo desde el cargo más antiguo sin pagar (solo si tiene saldo)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ResumenCuenta(CuentaResponse cuenta, int cargosPendientes, BigDecimal saldo, Instant ultimoMovimiento,
		Integer diasDebiendo) {
}
