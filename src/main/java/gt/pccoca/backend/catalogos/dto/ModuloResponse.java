package gt.pccoca.backend.catalogos.dto;

import gt.pccoca.backend.catalogos.entity.ModuloTramite;
import java.util.UUID;

public record ModuloResponse(UUID id, String nombre, int orden) {

	public static ModuloResponse de(ModuloTramite m) {
		return new ModuloResponse(m.getId(), m.getNombre(), m.getOrden());
	}
}
