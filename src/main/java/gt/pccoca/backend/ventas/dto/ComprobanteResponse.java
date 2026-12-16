package gt.pccoca.backend.ventas.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.productos.entity.Presentacion;
import gt.pccoca.backend.ventas.entity.Comprobante;
import gt.pccoca.backend.ventas.entity.LineaComprobante;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** El comprobante como lo imprime el front. Sin costos: el empleado nunca los ve. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ComprobanteResponse(
		UUID id,
		String numero,
		Instant fecha,
		String atendio,
		String usuario,
		List<Linea> lineas,
		BigDecimal subtotal,
		Vale vale,
		BigDecimal total) {

	public static ComprobanteResponse de(Comprobante c) {
		return new ComprobanteResponse(c.getId(), c.getNumero(), c.getFecha(), c.getAtendio(), c.getUsuario(),
				c.getLineas().stream().map(Linea::de).toList(), c.getSubtotal(),
				c.getValeMonto() == null ? null : new Vale(c.getValeMonto(), c.getValeAutorizo(), c.getValeMotivo()),
				c.getTotal());
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Linea(UUID productoId, String codigo, String nombre, Presentacion presentacion, String nombrePaquete,
			String nombreUnidad, int cantidad, BigDecimal precioUnitario, BigDecimal subtotal, BigDecimal descuento) {

		static Linea de(LineaComprobante l) {
			return new Linea(l.getProductoId(), l.getCodigo(), l.getNombre(), l.getPresentacion(), l.getNombrePaquete(),
					l.getNombreUnidad(), l.getCantidad(), l.getPrecioUnitario(), l.getSubtotal(), l.getDescuento());
		}
	}

	public record Vale(BigDecimal monto, String autorizo, String motivo) {
	}
}
