package gt.pccoca.backend.productos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;

/** Unidades de una compra anterior, con su costo por unidad (se venden primero). */
@Embeddable
public class Lote {

	@Column(nullable = false)
	private int unidades;

	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal costo;

	protected Lote() {
	}

	public Lote(int unidades, BigDecimal costo) {
		this.unidades = unidades;
		this.costo = costo;
	}

	public int getUnidades() {
		return unidades;
	}

	public BigDecimal getCosto() {
		return costo;
	}
}
