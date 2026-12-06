package gt.pccoca.backend.ventas.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/**
 * Línea del comprobante, con copia del producto de ese día y el costo real de lo que salió, por
 * lotes. El costo nunca va al empleado.
 */
@Entity
@Table(name = "linea_comprobante")
public class LineaComprobante extends LineaConProducto {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "comprobante_id", nullable = false, updatable = false)
	private Comprobante comprobante;

	@Column(nullable = false, updatable = false)
	private int orden;

	/** Parte del vale que le toca a esta línea. */
	@Column(precision = 12, scale = 2, updatable = false)
	private BigDecimal descuento;

	protected LineaComprobante() {
	}

	public LineaComprobante(Copia copia, BigDecimal costoUnitario) {
		super(copia);
		setCostoUnitario(costoUnitario);
	}

	void asignar(Comprobante comprobante, int orden) {
		this.comprobante = comprobante;
		this.orden = orden;
	}

	public void setDescuento(BigDecimal descuento) {
		this.descuento = descuento;
	}

	public BigDecimal getDescuento() {
		return descuento;
	}
}
