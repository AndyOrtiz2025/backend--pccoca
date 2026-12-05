package gt.pccoca.backend.productos.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.productos.entity.Categoria;
import gt.pccoca.backend.productos.entity.Producto;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Producto completo (Paola y Oscar). Misma forma que {@code Producto} en src/types/producto.ts. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProductoResponse(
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
		Mayoreo mayoreo,
		BigDecimal costo,
		boolean aplicaConsumoInterno,
		Fraccionable fraccionable,
		Stock stock,
		Alerta alerta,
		UUID proveedorId,
		boolean activo,
		List<LoteDto> lotes,
		PrecioProgramado precioProgramado) {

	/** Ruta del BFF de Next.js que sirve la foto (el navegador nunca llama al backend). */
	public static String urlImagen(UUID imagenId) {
		return imagenId == null ? null : "/api/imagenes/" + imagenId;
	}

	public static ProductoResponse de(Producto p) {
		return new ProductoResponse(p.getId(), p.getCodigo(), p.getCodigoBarras(), p.getNombre(), p.getDescripcion(),
				urlImagen(p.getImagenId()), p.getCategoria(), p.getSubcategoria(), p.getNombreUnidad(), p.getPrecio(),
				Mayoreo.de(p.getMayoreoDesde(), p.getMayoreoPrecio()), p.getCosto(), p.isAplicaConsumoInterno(),
				Fraccionable.de(p, true), Stock.de(p), new Alerta(p.getAlertaBajo(), p.getAlertaMedio()),
				p.getProveedorId(), p.isActivo(),
				p.getLotes().isEmpty() ? null : p.getLotes().stream().map(l -> new LoteDto(l.getUnidades(), l.getCosto())).toList(),
				p.tienePrecioProgramado() ? new PrecioProgramado(p.getProgramadoPrecio(), p.getProgramadoPrecioPaquete(),
						p.getProgramadoFecha(), p.getProgramadoPor()) : null);
	}

	public record Mayoreo(int desde, BigDecimal precio) {

		static Mayoreo de(Integer desde, BigDecimal precio) {
			return desde == null || precio == null ? null : new Mayoreo(desde, precio);
		}
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Fraccionable(int unidadesPorPaquete, String nombrePaquete, boolean vendeCaja, BigDecimal precioPaquete,
			Mayoreo mayoreoPaquete, String codigoBarrasPaquete, BigDecimal costoPaquete) {

		/** {@code conCosto = false} para el empleado: nunca ve el costo. */
		public static Fraccionable de(Producto p, boolean conCosto) {
			if (!p.esFraccionable()) {
				return null;
			}
			return new Fraccionable(p.getUnidadesPorPaquete(), p.getNombrePaquete(), p.seVendeLaCaja(),
					p.getPrecioPaquete() == null ? BigDecimal.ZERO : p.getPrecioPaquete(),
					Mayoreo.de(p.getMayoreoPaqueteDesde(), p.getMayoreoPaquetePrecio()), p.getCodigoBarrasPaquete(),
					conCosto ? p.getCostoPaquete() : null);
		}
	}

	/** {"tipo":"simple","disponible":18} o {"tipo":"fraccionable","paquetes":3,"sueltas":5}. */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Stock(String tipo, Integer disponible, Integer paquetes, Integer sueltas) {

		public static Stock de(Producto p) {
			return p.esFraccionable() ? new Stock("fraccionable", null, p.getStockPaquetes(), p.getStockSueltas())
					: new Stock("simple", p.getStockDisponible(), null, null);
		}
	}

	public record Alerta(int bajo, int medio) {
	}

	public record LoteDto(int unidades, BigDecimal costo) {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record PrecioProgramado(BigDecimal precio, BigDecimal precioPaquete, Instant fecha, String por) {
	}
}
