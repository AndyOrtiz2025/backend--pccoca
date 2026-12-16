package gt.pccoca.backend.inventario.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.productos.entity.Categoria;
import gt.pccoca.backend.productos.entity.NivelStock;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Pantalla de inventario (igual a Inventario de src/types/inventario.ts). */
public record Inventario(String dueno, List<Fila> filas, BigDecimal valorCosto, BigDecimal valorPrecio, int unidades,
		Map<String, Integer> conteo, int sinCosto, Mermas mermas) {

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Fila(UUID productoId, String codigo, String nombre, Categoria categoria, int unidades, String detalle,
			NivelStock nivel, BigDecimal costo, BigDecimal precio, BigDecimal valorCosto, BigDecimal valorPrecio) {
	}

	public record Mermas(List<Merma> lista, BigDecimal valor) {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Merma(Instant fecha, String nombre, int cantidad, String motivo, String registradoPor,
			BigDecimal valor) {
	}
}
