package gt.pccoca.backend.pedidos.dto;

import java.util.List;

/** Nuevo / Editar pedido. */
public record PedidoRequest(String proveedorId, String notas, List<Linea> lineas) {

	/**
	 * Un producto que ya tenemos ({@code productoId}) o el nombre de uno que no tenemos.
	 *
	 * @param traerDe lo que falta de un pedido anterior y se pasa a este
	 */
	public record Linea(String productoId, String nombre, String presentacion, Integer cantidad, TraerDe traerDe) {
	}

	public record TraerDe(String pedidoId, String lineaId) {
	}
}
