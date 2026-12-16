package gt.pccoca.backend.catalogos.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.catalogos.entity.OpcionServicio;
import gt.pccoca.backend.catalogos.entity.Servicio;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Servicio como lo ve el front ({@code ServicioTecnico}; para Oscar también sus cambios de
 * precio: {@code ServicioAdmin}).
 */
public record ServicioResponse(UUID id, String nombre, String descripcion, PrecioDto precio,
		@JsonInclude(JsonInclude.Include.NON_EMPTY) List<Opcion> opciones, String icono, boolean activo,
		@JsonInclude(JsonInclude.Include.NON_NULL) List<CambioPrecioResponse> cambios) {

	public record Opcion(UUID id, String nombre, BigDecimal precio) {

		static Opcion de(OpcionServicio o) {
			return new Opcion(o.getId(), o.getNombre(), o.getPrecio());
		}
	}

	public static ServicioResponse de(Servicio s, List<CambioPrecioResponse> cambios) {
		return new ServicioResponse(s.getId(), s.getNombre(), s.getDescripcion(), PrecioDto.de(s.getPrecio()),
				s.getOpciones().stream().map(Opcion::de).toList(), s.getIcono(), s.isActivo(), cambios);
	}
}
