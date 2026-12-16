package gt.pccoca.backend.procesos.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** La entrada como la ve el front ({@code EntradaTramite} o {@code EntradaServicio}). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record EntradaResponse(UUID id, String tipo, ClienteDto cliente, String notas, String enviadaPor, Instant fecha,
		boolean leida, UUID convertidaEn, Descartada descartada, Instant archivado, UUID tramiteId,
		String tramiteNombre, List<Documento> documentos, PagoDto pago, List<ArchivoResponse> archivos,
		String datosCliente, UUID servicioId, String servicioNombre, CobroDto cobro, String equipo, String marcaModelo,
		String falla, List<String> accesorios, Instant documentosBorrados) {

	public record Descartada(Instant fecha, String por) {
	}

	public record Documento(String nombre, boolean entregado) {
	}
}
