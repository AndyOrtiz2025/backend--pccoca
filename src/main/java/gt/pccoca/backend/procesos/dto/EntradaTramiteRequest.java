package gt.pccoca.backend.procesos.dto;

import java.util.List;

/** "Enviar entrada de trámite" (los archivos llegan aparte, en el multipart). */
public record EntradaTramiteRequest(ClienteDto cliente, String tramiteId, List<DocumentoDto> documentos, PagoDto pago,
		String datosCliente, String notas) {

	public record DocumentoDto(String nombre, Boolean entregado) {
	}
}
