package gt.pccoca.backend.ventas.dto;

import java.math.BigDecimal;
import java.util.List;

/** "¿Se puede dar este vale?" antes de confirmar. */
public record RevisarValeRequest(List<LineaCarrito> lineas, BigDecimal monto) {
}
