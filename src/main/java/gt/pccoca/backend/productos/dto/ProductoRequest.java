package gt.pccoca.backend.productos.dto;

import java.math.BigDecimal;

/**
 * Formulario "Nuevo / Editar producto" (parte "datos" del multipart). Igual a
 * {@code ProductoInput} del front; las reglas se revisan en {@code ReglasProducto}.
 */
public record ProductoRequest(
		String nombre,
		String codigo,
		String codigoBarras,
		String categoria,
		String subcategoria,
		String descripcion,
		BigDecimal precio,
		BigDecimal costo,
		Mayoreo mayoreo,
		String nombreUnidad,
		Boolean aplicaConsumoInterno,
		Fraccionable fraccionable,
		Integer stockInicial,
		Integer sueltasIniciales,
		Alerta alerta,
		String proveedorId) {

	public record Mayoreo(Integer desde, BigDecimal precio) {
	}

	public record Fraccionable(Integer unidadesPorPaquete, String nombrePaquete, Boolean vendeCaja,
			BigDecimal precioPaquete, Mayoreo mayoreoPaquete, BigDecimal costoPaquete, String codigoBarrasPaquete) {

		public boolean vende() {
			return !Boolean.FALSE.equals(vendeCaja);
		}
	}

	public record Alerta(Integer bajo, Integer medio) {
	}
}
