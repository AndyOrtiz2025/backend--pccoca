package gt.pccoca.backend.productos.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.productos.entity.Categoria;
import gt.pccoca.backend.productos.entity.NivelStock;
import gt.pccoca.backend.productos.entity.Producto;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Lo que recibe el Empleado: sin costo, sin cantidades exactas, sin lotes ni proveedor. Solo el
 * semáforo y los avisos para abrir cajas. Se arma con una lista de campos PERMITIDOS: si mañana
 * se agrega un dato sensible al producto, no se filtra por accidente.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProductoVenta(
		UUID id,
		String codigo,
		String codigoBarras,
		String nombre,
		String descripcion,
		String imagenUrl,
		Categoria categoria,
		String subcategoria,
		String nombreUnidad,
		BigDecimal precio,
		ProductoResponse.Mayoreo mayoreo,
		boolean aplicaConsumoInterno,
		boolean activo,
		ProductoResponse.Fraccionable fraccionable,
		Disponibilidad disponibilidad) {

	public static ProductoVenta de(Producto p) {
		return new ProductoVenta(p.getId(), p.getCodigo(), p.getCodigoBarras(), p.getNombre(), p.getDescripcion(),
				ProductoResponse.urlImagen(p.getImagenId()), p.getCategoria(), p.getSubcategoria(), p.getNombreUnidad(),
				p.getPrecio(), ProductoResponse.Mayoreo.de(p.getMayoreoDesde(), p.getMayoreoPrecio()),
				p.isAplicaConsumoInterno(), p.isActivo(), ProductoResponse.Fraccionable.de(p, false),
				new Disponibilidad(p.nivel(), p.unidadesTotales() <= 0,
						p.esFraccionable() ? p.getStockSueltas() <= 0 : null,
						p.esFraccionable() ? p.getStockPaquetes() <= 0 : null));
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Disponibilidad(NivelStock nivel, boolean agotado, Boolean sinSueltas, Boolean sinPaquetes) {
	}
}
