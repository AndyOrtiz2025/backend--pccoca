package gt.pccoca.backend.inventario.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.inventario.entity.MovimientoInventario;
import gt.pccoca.backend.inventario.entity.TipoMovimiento;
import java.time.Instant;

/** Una línea del historial del producto (igual a EventoHistorial del front). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record EventoHistorial(Instant fecha, TipoMovimiento tipo, String detalle, Cambio cambio, String registradoPor,
		Cambio despues) {

	public record Cambio(int unidades, int paquetes) {
	}

	public static EventoHistorial de(MovimientoInventario m) {
		return new EventoHistorial(m.getFecha(), m.getTipo(), m.getDetalle(),
				new Cambio(m.getCambioUnidades(), m.getCambioPaquetes()), m.getRegistradoPor(),
				new Cambio(m.getDespuesUnidades(), m.getDespuesPaquetes()));
	}
}
