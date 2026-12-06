package gt.pccoca.backend.catalogos.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.catalogos.entity.Tramite;
import java.util.List;
import java.util.UUID;

/**
 * Trámite como lo ve el front ({@code Tramite}; para Paola también sus cambios de precio:
 * {@code TramiteAdmin}).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TramiteResponse(UUID id, UUID moduloId, String nombre, List<String> requisitos, PrecioDto precio,
		boolean activo, Boolean tarjetaSat, List<CambioPrecioResponse> cambios) {

	public static TramiteResponse de(Tramite t, List<CambioPrecioResponse> cambios) {
		return new TramiteResponse(t.getId(), t.getModuloId(), t.getNombre(), List.copyOf(t.getRequisitos()),
				PrecioDto.de(t.getPrecio()), t.isActivo(), t.isTarjetaSat() ? Boolean.TRUE : null, cambios);
	}
}
