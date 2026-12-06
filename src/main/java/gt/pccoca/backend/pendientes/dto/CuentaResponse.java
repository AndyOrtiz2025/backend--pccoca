package gt.pccoca.backend.pendientes.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.pendientes.entity.Cuenta;
import java.time.Instant;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record CuentaResponse(UUID id, String nombre, String grupo, String telefono, String notas, Instant creada) {

	public static CuentaResponse de(Cuenta c) {
		return new CuentaResponse(c.getId(), c.getNombre(), c.getGrupo(), c.getTelefono(), c.getNotas(), c.getCreada());
	}
}
