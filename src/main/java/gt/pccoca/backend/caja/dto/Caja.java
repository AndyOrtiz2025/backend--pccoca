package gt.pccoca.backend.caja.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Lo que muestra el cuadre de caja (como src/types/caja.ts del front). */
public final class Caja {

	private Caja() {
	}

	/** Lo que el sistema registró ese día, separado por de dónde vino. */
	/**
	 * Lo registrado en el sistema. {@code transferencias}: parte que se pagó por transferencia (trámites
	 * de Paola): cuenta como ingreso, pero no está en la caja.
	 */
	public record Sistema(BigDecimal ventasPaola, BigDecimal ventasOscar, BigDecimal tramites, BigDecimal servicios,
			BigDecimal abonos, BigDecimal devoluciones, BigDecimal total, BigDecimal transferencias,
			Cantidades cantidades) {
	}

	/** Trámite que Paola hizo por su cuenta y registró ya entregado; {@code medio}: "caja" o "transferencia". */
	public record DePaola(UUID id, String nombre, String cliente, BigDecimal monto, String medio) {
	}

	/** Cuántas ventas, trámites y servicios entregados, abonos y diferencias hubo. */
	public record Cantidades(int ventasPaola, int ventasOscar, int tramites, int servicios, int abonos,
			int devoluciones) {
	}

	/** Cuánto movió cada empleado (ventas, trámites o servicios cobrados, abonos y diferencias). */
	public record Empleado(String nombre, BigDecimal ventas, BigDecimal tramites, BigDecimal abonos,
			BigDecimal devoluciones, BigDecimal total) {
	}

	/** Dinero que salió de la caja para adelantos de gastos. */
	public record Salida(String concepto, BigDecimal monto, String registradoPor) {
	}

	/**
	 * El cierre guardado. {@code fondo}: con cuánto abrió; {@code contado}: lo recaudado en caja;
	 * {@code esperado} = fondo + sistema − salidas − transferencias; {@code diferencia} = contado −
	 * esperado (positiva: ingresos fuera del sistema como impresiones o copias; negativa: faltante).
	 */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Cuadre(BigDecimal fondo, BigDecimal contado, BigDecimal transferencias, BigDecimal aperturaManana,
			BigDecimal esperado, BigDecimal diferencia, String nota, String por, Instant fecha) {
	}

	/** El día. {@code fondoSugerido}: con cuánto dijo Paola que abriría hoy en el último cierre. */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Dia(String dia, Sistema sistema, List<Empleado> porEmpleado, List<Salida> salidas,
			BigDecimal totalSalidas, BigDecimal fondoSugerido, Cuadre cuadre, List<DePaola> dePaola) {
	}

	/**
	 * Un día del mes. {@code entro}: lo que entró ese día (recaudado − apertura + transferencias +
	 * salidas de caja); la diferencia es {@code entro} − sistema.
	 */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record ResumenDia(String dia, BigDecimal sistema, BigDecimal salidas, BigDecimal entro,
			BigDecimal diferencia, boolean cuadrado) {
	}

	/**
	 * Totales del mes por dónde vino el dinero. {@code fueraDelSistema}: lo que sobró en los cuadres;
	 * {@code total} = sistema + fuera del sistema − faltantes − salidas.
	 */
	public record Totales(BigDecimal ventasPaola, BigDecimal ventasOscar, BigDecimal tramites, BigDecimal servicios,
			BigDecimal abonos, BigDecimal devoluciones, BigDecimal fueraDelSistema, BigDecimal faltantes,
			BigDecimal salidas, BigDecimal total) {
	}

	public record Mes(String mes, List<ResumenDia> dias, Totales totales, int diasSinCuadre,
			List<Empleado> porEmpleado) {
	}
}
