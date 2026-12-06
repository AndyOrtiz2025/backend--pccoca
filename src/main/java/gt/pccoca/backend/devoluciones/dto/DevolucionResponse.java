package gt.pccoca.backend.devoluciones.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.devoluciones.entity.Devolucion;
import gt.pccoca.backend.devoluciones.entity.EstadoDevuelto;
import gt.pccoca.backend.devoluciones.entity.LineaDevolucion;
import gt.pccoca.backend.productos.entity.Presentacion;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** La devolución como la imprime el front ({@code Devolucion}). Sin costos. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DevolucionResponse(UUID id, String numero, Instant fecha, String atendio, String usuario,
		UUID comprobanteId, String numeroCompra, LocalDate fechaCompra, int dias, Autorizo autorizo, Integer vez,
		List<Linea> devuelto, BigDecimal saldo, List<Linea> llevo, BigDecimal totalLlevo, BigDecimal diferencia) {

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Linea(UUID productoId, String codigo, String nombre, Presentacion presentacion, String nombrePaquete,
			String nombreUnidad, int cantidad, BigDecimal precioUnitario, BigDecimal subtotal, EstadoDevuelto estado,
			String nota) {

		static Linea de(LineaDevolucion l) {
			return new Linea(l.getProductoId(), l.getCodigo(), l.getNombre(), l.getPresentacion(), l.getNombrePaquete(),
					l.getNombreUnidad(), l.getCantidad(), l.getPrecioUnitario(), l.getSubtotal(), l.getEstado(), l.getNota());
		}
	}

	public record Autorizo(String por, String motivo) {
	}

	public static DevolucionResponse de(Devolucion d) {
		return new DevolucionResponse(d.getId(), d.getNumero(), d.getFecha(), d.getAtendio(), d.getUsuario(),
				d.getComprobanteId(), d.getNumeroCompra(), d.getFechaCompra(), d.getDias(),
				d.getAutorizoPor() == null ? null : new Autorizo(d.getAutorizoPor(), d.getAutorizoMotivo()), d.getVez(),
				d.devuelto().stream().map(Linea::de).toList(), d.getSaldo(), d.llevo().stream().map(Linea::de).toList(),
				d.getTotalLlevo(), d.getDiferencia());
	}
}
