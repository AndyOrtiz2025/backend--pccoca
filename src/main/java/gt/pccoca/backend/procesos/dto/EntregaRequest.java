package gt.pccoca.backend.procesos.dto;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Al entregar. Sin cuerpo o con {@code pagaraDespues} falso: pagó todo. Con {@code pagaraDespues}:
 * paga {@code pagaAhora} (puede ser 0) y el resto se carga a su cuenta de Pendientes
 * ({@code cuentaId}, o una nueva o la que ya tenga con {@code nuevaCuenta} como nombre).
 */
public record EntregaRequest(Boolean pagaraDespues, BigDecimal pagaAhora, UUID cuentaId, String nuevaCuenta,
		String telefono) {
}
