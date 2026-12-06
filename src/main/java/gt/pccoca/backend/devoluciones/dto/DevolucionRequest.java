package gt.pccoca.backend.devoluciones.dto;

import java.util.List;

/**
 * Registrar devolución: qué devuelve y qué se lleva. Los precios y el saldo los calcula el
 * servidor.
 *
 * @param comprobanteId la venta original, si trajo comprobante
 * @param fechaCompra sin comprobante: cuándo dice que lo compró (AAAA-MM-DD)
 * @param autorizo fuera de plazo o boleta ya usada: quién lo autorizó y por qué
 */
public record DevolucionRequest(String comprobanteId, String fechaCompra, List<Devuelto> devuelto, List<Llevo> llevo,
		Autorizo autorizo) {

	public record Devuelto(String productoId, String presentacion, Integer cantidad, String estado, String nota) {
	}

	public record Llevo(String productoId, String presentacion, Integer cantidad) {
	}

	public record Autorizo(String por, String motivo) {
	}
}
