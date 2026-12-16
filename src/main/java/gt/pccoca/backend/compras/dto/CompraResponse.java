package gt.pccoca.backend.compras.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.compras.entity.Compra;
import gt.pccoca.backend.compras.entity.LineaCompra;
import gt.pccoca.backend.productos.entity.Presentacion;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/**
 * La compra como la ve el front ({@code Compra}, o {@code CompraDetallada} con el nombre del
 * producto en cada línea).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CompraResponse(UUID id, UUID proveedorId, Instant fecha, String factura, List<Linea> lineas,
		BigDecimal total, String registradoPor) {

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Linea(UUID productoId, Presentacion presentacion, int cantidad, int danadas, BigDecimal costoUnitario,
			BigDecimal subtotal, String nombre, String codigo, String nombrePaquete) {
	}

	/** Datos del producto para el detalle (null en la respuesta de registrar). */
	public record DatosProducto(String nombre, String codigo, String nombrePaquete) {
	}

	public static CompraResponse de(Compra c) {
		return de(c, l -> null);
	}

	public static CompraResponse de(Compra c, Function<UUID, DatosProducto> producto) {
		return new CompraResponse(c.getId(), c.getProveedorId(), c.getFecha(), c.getFactura(),
				c.getLineas().stream().map(l -> linea(l, producto.apply(l.getProductoId()))).toList(), c.getTotal(),
				c.getRegistradoPor());
	}

	private static Linea linea(LineaCompra l, DatosProducto p) {
		return new Linea(l.getProductoId(), l.getPresentacion(), l.getCantidad(), l.getDanadas(), l.getCostoUnitario(),
				l.getSubtotal(), p == null ? null : p.nombre(), p == null ? null : p.codigo(),
				p == null ? null : p.nombrePaquete());
	}
}
