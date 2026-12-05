package gt.pccoca.backend.pedidos.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.pedidos.entity.EstadoLineaPedido;
import gt.pccoca.backend.pedidos.entity.EstadoPedido;
import gt.pccoca.backend.pedidos.entity.LineaPedido;
import gt.pccoca.backend.pedidos.entity.Pedido;
import gt.pccoca.backend.pedidos.entity.RecepcionPedido;
import gt.pccoca.backend.productos.entity.Categoria;
import gt.pccoca.backend.productos.entity.Presentacion;
import gt.pccoca.backend.proveedores.dto.ProveedorResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/**
 * El pedido como lo ve el front: {@code Pedido} al crearlo o editarlo; {@code DetallePedido} (con
 * el proveedor, el estado y cada línea con su producto, stock y último costo) en el detalle.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PedidoResponse(UUID id, String numero, UUID proveedorId, String admin, Instant fecha, String creadoPor,
		String notas, List<Linea> lineas, List<Recepcion> recepciones, ProveedorResponse proveedor,
		EstadoPedido estado) {

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Linea(UUID id, UUID productoId, String nombre, Presentacion presentacion, int cantidad, int recibidas,
			EstadoLineaPedido estado, String movidaA, String codigo, Categoria categoria, String nombrePaquete,
			Integer unidadesPorPaquete, String stock, BigDecimal costo, Integer faltan) {

		public static Linea de(LineaPedido l) {
			return new Linea(l.getId(), l.getProductoId(), l.getNombre(), l.getPresentacion(), l.getCantidad(),
					l.getRecibidas(), l.getEstado(), l.getMovidaA(), null, null, null, null, null, null, null);
		}

		public Linea con(String codigo, Categoria categoria, String nombrePaquete, Integer unidadesPorPaquete,
				String stock, BigDecimal costo) {
			return new Linea(id, productoId, nombre, presentacion, cantidad, recibidas, estado, movidaA, codigo, categoria,
					nombrePaquete, unidadesPorPaquete, stock, costo, faltan);
		}

		public Linea conFaltan(int faltan) {
			return new Linea(id, productoId, nombre, presentacion, cantidad, recibidas, estado, movidaA, codigo, categoria,
					nombrePaquete, unidadesPorPaquete, stock, costo, faltan);
		}
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Recepcion(Instant fecha, String por, UUID compraId, BigDecimal total, String factura) {

		static Recepcion de(RecepcionPedido r) {
			return new Recepcion(r.getFecha(), r.getPor(), r.getCompraId(), r.getTotal(), r.getFactura());
		}
	}

	public static PedidoResponse de(Pedido p) {
		return new PedidoResponse(p.getId(), p.getNumero(), p.getProveedorId(), p.getAdmin(), p.getFecha(),
				p.getCreadoPor(), p.getNotas(), p.getLineas().stream().map(Linea::de).toList(),
				p.getRecepciones().stream().map(Recepcion::de).toList(), null, null);
	}

	public static PedidoResponse detalle(Pedido p, ProveedorResponse proveedor, Function<LineaPedido, Linea> linea) {
		return new PedidoResponse(p.getId(), p.getNumero(), p.getProveedorId(), p.getAdmin(), p.getFecha(),
				p.getCreadoPor(), p.getNotas(), p.getLineas().stream().map(linea).toList(),
				p.getRecepciones().stream().map(Recepcion::de).toList(), proveedor, p.estado());
	}
}
