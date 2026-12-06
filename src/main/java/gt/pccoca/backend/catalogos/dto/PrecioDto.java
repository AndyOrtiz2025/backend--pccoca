package gt.pccoca.backend.catalogos.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.catalogos.entity.Precio;
import java.math.BigDecimal;

/** Precio como lo usa el front: {@code monto: null} = "Pendiente". */
public record PrecioDto(BigDecimal monto, @JsonInclude(JsonInclude.Include.NON_NULL) BigDecimal montoMax,
		@JsonInclude(JsonInclude.Include.NON_NULL) String nota) {

	public static PrecioDto de(Precio p) {
		return p == null ? new PrecioDto(null, null, null) : new PrecioDto(p.getMonto(), p.getMontoMax(), p.getNota());
	}
}
