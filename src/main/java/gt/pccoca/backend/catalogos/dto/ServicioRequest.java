package gt.pccoca.backend.catalogos.dto;

import java.math.BigDecimal;
import java.util.List;

/** Nuevo / Editar servicio técnico (Oscar). Con opciones, el precio sale de ellas. */
public record ServicioRequest(String nombre, String descripcion, String icono, PrecioRequest precio, String nota,
		List<Opcion> opciones) {

	public record Opcion(String nombre, BigDecimal precio) {
	}
}
