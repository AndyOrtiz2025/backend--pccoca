package gt.pccoca.backend.compras.entity;

import gt.pccoca.backend.inventario.entity.PresentacionBd;
import gt.pccoca.backend.productos.entity.Presentacion;
import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

/** Una línea de la compra: lo que llegó bueno (entra al stock) y lo dañado (va a reclamo). */
@Entity
@Table(name = "linea_compra")
public class LineaCompra extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "compra_id", nullable = false, updatable = false)
	private Compra compra;

	@Column(nullable = false, updatable = false)
	private int orden;

	@Column(name = "producto_id", nullable = false, updatable = false)
	private UUID productoId;

	@Convert(converter = PresentacionBd.class)
	@Column(nullable = false, updatable = false, length = 8)
	private Presentacion presentacion;

	@Column(nullable = false, updatable = false)
	private int cantidad;

	@Column(nullable = false, updatable = false)
	private int danadas;

	/** De una unidad o de una caja, según la presentación. */
	@Column(name = "costo_unitario", nullable = false, precision = 12, scale = 2, updatable = false)
	private BigDecimal costoUnitario;

	/** Lo que se pagó por la línea (buenas + dañadas). */
	@Column(nullable = false, precision = 12, scale = 2, updatable = false)
	private BigDecimal subtotal;

	protected LineaCompra() {
	}

	public LineaCompra(UUID productoId, Presentacion presentacion, int cantidad, int danadas, BigDecimal costoUnitario,
			BigDecimal subtotal) {
		this.productoId = productoId;
		this.presentacion = presentacion;
		this.cantidad = cantidad;
		this.danadas = danadas;
		this.costoUnitario = costoUnitario;
		this.subtotal = subtotal;
	}

	void asignar(Compra compra, int orden) {
		this.compra = compra;
		this.orden = orden;
	}

	public Compra getCompra() {
		return compra;
	}

	public UUID getProductoId() {
		return productoId;
	}

	public Presentacion getPresentacion() {
		return presentacion;
	}

	public int getCantidad() {
		return cantidad;
	}

	public int getDanadas() {
		return danadas;
	}

	public BigDecimal getCostoUnitario() {
		return costoUnitario;
	}

	public BigDecimal getSubtotal() {
		return subtotal;
	}
}
