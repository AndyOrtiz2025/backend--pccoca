package gt.pccoca.backend.devoluciones.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.devoluciones.entity.EstadoDevuelto;
import gt.pccoca.backend.productos.entity.Presentacion;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * La venta buscada por su número, con lo que todavía se puede devolver y lo que ya se hizo con
 * esa boleta.
 */
public record VentaParaDevolucion(UUID id, String numero, Instant fecha, String atendio, int dias,
		List<Anterior> anteriores, List<Linea> lineas) {

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Linea(UUID productoId, String codigo, String nombre, Presentacion presentacion, String nombrePaquete,
			BigDecimal precioUnitario, int vendidas, int devueltas, int disponibles) {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Anterior(String numero, Instant fecha, String atendio, DevolucionResponse.Autorizo autorizo,
			List<Devuelto> devuelto, List<Llevo> llevo) {
	}

	public record Devuelto(String nombre, int cantidad, EstadoDevuelto estado) {
	}

	public record Llevo(String nombre, int cantidad) {
	}
}
