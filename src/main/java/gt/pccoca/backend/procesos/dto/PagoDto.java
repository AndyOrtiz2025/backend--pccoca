package gt.pccoca.backend.procesos.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;

/** Lo que se acordó en mostrador: cancelado, pendiente (no cancelado) o anticipo con su monto. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PagoDto(String estado, BigDecimal anticipo) {
}
