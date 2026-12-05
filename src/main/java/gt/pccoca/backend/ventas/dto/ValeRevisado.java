package gt.pccoca.backend.ventas.dto;

import java.math.BigDecimal;

/** Solo si se puede y el nuevo total: nunca el costo ni la ganancia (el empleado no los ve). */
public record ValeRevisado(BigDecimal subtotal, BigDecimal descuento, BigDecimal total) {
}
