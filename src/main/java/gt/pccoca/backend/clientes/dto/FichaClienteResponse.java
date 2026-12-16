package gt.pccoca.backend.clientes.dto;

import java.util.List;

/** Ficha y nombres para sugerir (los de siempre y los que Paola ya usó). */
public record FichaClienteResponse(ClienteResponse cliente, List<String> sugerenciasDatos,
		List<String> sugerenciasServicios) {
}
