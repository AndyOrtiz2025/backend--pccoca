package gt.pccoca.backend.catalogos.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.catalogos.entity.CambioPrecio;
import java.time.Instant;
import java.util.UUID;

/** Un cambio de precio del catálogo: quién, cuándo, de cuánto a cuánto. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CambioPrecioResponse(UUID tramiteId, UUID servicioId, Instant fecha, String por, PrecioDto antes,
		PrecioDto ahora) {

	public static CambioPrecioResponse de(CambioPrecio c) {
		return new CambioPrecioResponse(c.getTramiteId(), c.getServicioId(), c.getFecha(), c.getPor(),
				PrecioDto.de(c.getAntes()), PrecioDto.de(c.getAhora()));
	}
}
