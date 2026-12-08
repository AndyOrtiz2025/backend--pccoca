package gt.pccoca.backend.reportes.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.productos.entity.Presentacion;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** El reporte del mes de Paola u Oscar (como src/types/reporte.ts del front). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Reporte(String dueno, String mes, List<Linea> lineas, BigDecimal ventasProductos, Servicios servicios,
		BigDecimal ingresos, BigDecimal costoVendido, BigDecimal gananciaProductos, int lineasSinCosto, Gastos gastos,
		BigDecimal gananciaNeta, Anterior anterior, List<Top> top, List<SinMovimiento> sinMovimiento, Mermas mermas,
		Descuentos descuentos, Devoluciones devoluciones, Reclamos reclamos, Compras compras,
		List<VentaEmpleado> porEmpleado, Dias dias, BigDecimal cobradoPendientes, Externos externos) {

	public record Linea(String linea, BigDecimal monto) {
	}

	public record Servicios(String etiqueta, BigDecimal monto, int cantidad) {
	}

	/** Lo que sobró en los cuadres del mes (impresiones, copias, internet…): es del negocio, no suma a la ganancia. */
	public record Externos(BigDecimal total) {
	}

	/** Un gasto del mes con lo que ya se adelantó y lo que queda pendiente de pagar. */
	public record GastoItem(String id, String nombre, BigDecimal monto, boolean fijo, List<Adelanto> adelantos,
			BigDecimal adelantado, BigDecimal pendiente) {

		public static GastoItem sinAdelantos(String id, String nombre, BigDecimal monto, boolean fijo) {
			return new GastoItem(id, nombre, monto, fijo, List.of(), BigDecimal.ZERO, monto);
		}
	}

	/** Un adelanto (abono) a un gasto. {@code deCaja}: el dinero salió de la caja ese día. */
	public record Adelanto(UUID id, String dia, BigDecimal monto, boolean deCaja, String registradoPor) {
	}

	public record Gastos(List<GastoItem> items, BigDecimal insumos, BigDecimal total, BigDecimal adelantado,
			BigDecimal pendiente) {
	}

	public record Anterior(BigDecimal ingresos, BigDecimal gananciaNeta) {
	}

	public record Top(UUID productoId, String codigo, String nombre, int cantidad, BigDecimal monto) {
	}

	public record SinMovimiento(UUID productoId, String codigo, String nombre) {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Merma(Instant fecha, String nombre, Presentacion presentacion, int cantidad, String motivo,
			String registradoPor, BigDecimal valor) {
	}

	public record Mermas(List<Merma> lista, int unidades, BigDecimal valor) {
	}

	public record Descuento(Instant fecha, UUID comprobanteId, BigDecimal monto, String autorizo, String motivo,
			String atendio) {
	}

	public record Descuentos(int cantidad, BigDecimal total, Map<String, BigDecimal> porAutorizo,
			List<Descuento> lista) {
	}

	public record Devoluciones(int cantidad, BigDecimal valorDevuelto, int defectuosos, BigDecimal diferenciaPagada,
			int fueraDePlazo) {
	}

	public record Reclamos(int pendientes, BigDecimal valorPendiente, int repuestos, BigDecimal reembolsado,
			BigDecimal perdida) {
	}

	public record PorProveedor(String nombre, BigDecimal total) {
	}

	public record Compras(BigDecimal total, int cantidad, List<PorProveedor> porProveedor) {
	}

	/** Ventas de mostrador de cada empleado en el mes (solo las líneas de quien ve el reporte). */
	public record VentaEmpleado(String nombre, BigDecimal total, int ventas) {
	}

	/** Un día del mes con lo vendido (AAAA-MM-DD). */
	public record Dia(String dia, BigDecimal total, int ventas) {
	}

	/** El día que más se vendió y el más flojo (entre los días con ventas). */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Dias(Dia mejor, Dia flojo) {
	}
}
