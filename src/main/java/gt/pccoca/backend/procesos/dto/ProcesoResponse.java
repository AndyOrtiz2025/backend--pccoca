package gt.pccoca.backend.procesos.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** El proceso como lo ve el front ({@code TramiteEnProceso} o {@code ServicioEnProceso}). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProcesoResponse(UUID id, String tipo, String responsable, ClienteDto cliente, Instant fechaIngreso,
		String estado, Instant listoDesde, List<NotaResponse> notas, UUID entradaId, CobroDto cobro,
		PagoDto pagoEntrada, Entrega entrega, Instant archivado, List<ArchivoResponse> archivosEntrega,
		UUID tramiteId, String tramiteNombre, Boolean llevaTarjetaSat, TarjetaSatDto tarjetaSat, String equipo,
		String marcaModelo, String falla, List<String> accesorios) {

	public record Entrega(Instant fecha, String entregadoPor) {
	}
}
