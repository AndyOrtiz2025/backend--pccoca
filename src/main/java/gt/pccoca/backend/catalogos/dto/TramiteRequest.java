package gt.pccoca.backend.catalogos.dto;

import java.util.List;

/** Nuevo / Editar trámite del catálogo. */
public record TramiteRequest(String moduloId, String nombre, List<String> requisitos, PrecioRequest precio,
		String nota, Boolean tarjetaSat) {
}
