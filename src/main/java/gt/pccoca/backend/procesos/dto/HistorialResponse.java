package gt.pccoca.backend.procesos.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;

/** Lo entregado y lo descartado de Paola u Oscar, hasta que lo vacíen. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record HistorialResponse(List<ProcesoResponse> entregados, List<EntradaResponse> descartadas,
		Instant ultimoVaciado) {
}
