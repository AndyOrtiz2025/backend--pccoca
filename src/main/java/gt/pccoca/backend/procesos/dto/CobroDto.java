package gt.pccoca.backend.procesos.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;

/** Cuánto se cobra al entregar, lo que el cliente ya dejó y el detalle ("Office · 1 año"). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CobroDto(BigDecimal total, BigDecimal anticipo, String detalle) {
}
