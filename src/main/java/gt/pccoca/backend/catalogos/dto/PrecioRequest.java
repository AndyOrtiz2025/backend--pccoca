package gt.pccoca.backend.catalogos.dto;

import java.math.BigDecimal;

/** Precio en el formulario: tipo fijo, rango o pendiente. */
public record PrecioRequest(String tipo, BigDecimal monto, BigDecimal montoMax) {
}
