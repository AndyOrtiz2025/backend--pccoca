package gt.pccoca.backend.pendientes.dto;

import java.math.BigDecimal;
import java.util.List;

/** "Dejo un abono" ({@code monto}) o "vamos a pagar esto" ({@code cargoIds}). */
public record PagoRequest(BigDecimal monto, List<String> cargoIds, String nota) {
}
