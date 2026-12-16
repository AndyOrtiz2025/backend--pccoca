package gt.pccoca.backend.pedidos.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Cada vez que se revisa un paquete que llegó para el pedido (con la compra que se registró). */
@Entity
@Table(name = "recepcion_pedido")
public class RecepcionPedido extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "pedido_id", nullable = false, updatable = false)
	private Pedido pedido;

	@Column(nullable = false, updatable = false)
	private int orden;

	@Column(nullable = false, updatable = false)
	private Instant fecha;

	@Column(nullable = false, updatable = false, length = 60)
	private String por;

	@Column(name = "compra_id", updatable = false)
	private UUID compraId;

	@Column(precision = 12, scale = 2, updatable = false)
	private BigDecimal total;

	@Column(length = 40, updatable = false)
	private String factura;

	protected RecepcionPedido() {
	}

	public RecepcionPedido(Instant fecha, String por, UUID compraId, BigDecimal total, String factura) {
		this.fecha = fecha;
		this.por = por;
		this.compraId = compraId;
		this.total = total;
		this.factura = factura;
	}

	void asignar(Pedido pedido, int orden) {
		this.pedido = pedido;
		this.orden = orden;
	}

	public Instant getFecha() {
		return fecha;
	}

	public String getPor() {
		return por;
	}

	public UUID getCompraId() {
		return compraId;
	}

	public BigDecimal getTotal() {
		return total;
	}

	public String getFactura() {
		return factura;
	}
}
