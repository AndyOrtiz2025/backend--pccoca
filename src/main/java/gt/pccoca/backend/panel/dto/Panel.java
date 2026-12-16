package gt.pccoca.backend.panel.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.procesos.dto.ProcesoResponse;
import gt.pccoca.backend.productos.entity.NivelStock;
import gt.pccoca.backend.ventas.dto.ComprobanteResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Lo que muestran los dashboards (como src/types/dashboard.ts del front). */
public final class Panel {

	private Panel() {
	}

	/** Dashboard del empleado: solo SUS ventas de hoy y sin costos. */
	public record ResumenEmpleado(Ventas ventas, List<ProcesoResponse> listos, PorCobrar porCobrar,
			Devoluciones devolucionesHoy) {
	}

	public record Ventas(BigDecimal total, int cantidad, int unidades, List<ComprobanteResponse> ultimas) {
	}

	public record PorCobrar(BigDecimal total, int cuentas) {
	}

	public record Devoluciones(int cantidad, BigDecimal valor) {
	}

	public record Dia(BigDecimal total, int ventas) {
	}

	public record EnProceso(int total, int listos) {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record StockBajo(UUID productoId, String nombre, String codigo, int unidades, NivelStock nivel,
			Bodega bodega) {
	}

	/** Cajas cerradas en bodega (solo productos cuya caja no se vende) y cómo se llaman. */
	public record Bodega(int cajas, String nombre) {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record ProveedorHoy(UUID id, String nombre, String telefono) {
	}

	public record RecordatorioHoy(UUID id, String titulo, Instant proxima) {
	}

	public record VentaEmpleado(String nombre, BigDecimal total, int ventas) {
	}

	public record ProductoDia(String nombre, int cantidad, BigDecimal total) {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Movimiento(String nombre, int cantidad, String motivo, String registradoPor) {
	}

	/**
	 * Trámite (Paola) o servicio técnico (Oscar) entregado ese día, con lo que se cobró al entregar y,
	 * si quedó debiendo, lo que se cargó a Pendientes ({@code fiado}).
	 */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Entregado(UUID id, String cliente, String nombre, BigDecimal cobrado, String entregadoPor,
			Instant fecha, BigDecimal fiado) {
	}

	/** Resumen de un día, solo con las líneas de quien lo ve. */
	public record ResumenDia(String dia, BigDecimal total, int ventas, int unidades, List<VentaEmpleado> porEmpleado,
			List<ProductoDia> productos, List<Movimiento> consumos, List<Movimiento> mermas, int entradas,
			List<Entregado> entregados) {
	}

	/** Uno de los 10 más vendidos desde que se usa el sistema (unidades y lo cobrado). */
	public record TopProducto(String nombre, int cantidad, BigDecimal total) {
	}

	/** Lo vendido (líneas propias) en un día de los últimos 7. */
	public record VentaDia(String dia, BigDecimal total) {
	}

	/** Producto activo que no se ha vendido en los últimos 30 días. */
	public record ProductoQuieto(UUID id, String nombre, String codigo, int stock) {
	}

	/** Cuántos productos llevan 30 días sin venderse y los primeros de la lista. */
	public record SinMovimiento(int total, List<ProductoQuieto> productos) {
	}

	/**
	 * Dashboard de Paola u Oscar. Además de lo del prototipo: ventas de ayer (para comparar), pedidos
	 * por recibir, trabajos atrasados (más de 7 días sin estar listos), solo para Paola lo que deben
	 * los clientes en Pendientes, el top 10 de siempre, las ventas de la semana y lo que no se mueve.
	 */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Dashboard(String dueno, Dia hoy, Dia ayer, EnProceso enProceso, int entradasSinLeer,
			int comentariosPorAtender, List<StockBajo> stockBajo, List<ProveedorHoy> proveedoresHoy,
			int reclamosPendientes, Devoluciones devolucionesHoy, List<RecordatorioHoy> recordatorios,
			ResumenDia resumen, int pedidosPorRecibir, int atrasados, PorCobrar porCobrar,
			List<TopProducto> topProductos, List<VentaDia> ventasSemana, SinMovimiento sinMovimiento) {
	}
}
