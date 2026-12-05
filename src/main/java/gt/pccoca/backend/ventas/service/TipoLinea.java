package gt.pccoca.backend.ventas.service;

import gt.pccoca.backend.inventario.entity.TipoMovimiento;
import java.util.Arrays;
import java.util.Optional;

/** Tipos de línea del carrito: lo que se cobra, lo que usa el negocio y lo que se perdió. */
public enum TipoLinea {

	VENTA("venta", TipoMovimiento.VENTA),
	CONSUMO_INTERNO("consumo_interno", TipoMovimiento.CONSUMO_INTERNO),
	MERMA("merma", TipoMovimiento.MERMA);

	private final String valor;
	private final TipoMovimiento movimiento;

	TipoLinea(String valor, TipoMovimiento movimiento) {
		this.valor = valor;
		this.movimiento = movimiento;
	}

	public TipoMovimiento movimiento() {
		return movimiento;
	}

	static Optional<TipoLinea> desde(String valor) {
		return Arrays.stream(values()).filter(t -> t.valor.equals(valor)).findFirst();
	}
}
