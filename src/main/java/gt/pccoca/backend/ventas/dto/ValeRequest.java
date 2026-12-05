package gt.pccoca.backend.ventas.dto;

import java.math.BigDecimal;

/** Vale de descuento: lo registra el empleado después de consultar con Paola u Oscar. */
public record ValeRequest(BigDecimal monto, String autorizo, String motivo) {
}
