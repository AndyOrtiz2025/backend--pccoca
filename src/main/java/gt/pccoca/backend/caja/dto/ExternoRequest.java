package gt.pccoca.backend.caja.dto;

import java.math.BigDecimal;

/** Un movimiento externo: qué fue (impresiones, copias…) y cuánto. */
public record ExternoRequest(String concepto, BigDecimal monto) {
}
