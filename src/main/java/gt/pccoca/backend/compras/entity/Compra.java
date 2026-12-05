package gt.pccoca.backend.compras.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Compra al proveedor: la llegada de mercadería, siempre al contado. Es de un admin (Paola u
 * Oscar), porque cada uno solo compra productos de sus categorías. Nunca se modifica.
 */
@Entity
@Table(name = "compra")
public class Compra extends BaseEntity {

	@Column(name = "proveedor_id", nullable = false, updatable = false)
	private UUID proveedorId;

	/** "paola" u "oscar". */
	@Column(nullable = false, updatable = false, length = 6)
	private String admin;

	@Column(nullable = false, updatable = false)
	private Instant fecha;

	@Column(length = 40, updatable = false)
	private String factura;

	@Column(nullable = false, precision = 12, scale = 2, updatable = false)
	private BigDecimal total;

	@Column(name = "usuario_id", nullable = false, updatable = false)
	private UUID usuarioId;

	@Column(name = "registrado_por", nullable = false, updatable = false, length = 60)
	private String registradoPor;

	@OneToMany(mappedBy = "compra", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("orden")
	private List<LineaCompra> lineas = new ArrayList<>();

	protected Compra() {
	}

	public Compra(UUID proveedorId, String admin, Instant fecha, String factura, UUID usuarioId, String registradoPor) {
		this.proveedorId = proveedorId;
		this.admin = admin;
		this.fecha = fecha;
		this.factura = factura;
		this.usuarioId = usuarioId;
		this.registradoPor = registradoPor;
	}

	public void agregar(LineaCompra linea) {
		linea.asignar(this, lineas.size());
		lineas.add(linea);
	}

	public void setTotal(BigDecimal total) {
		this.total = total;
	}

	public UUID getProveedorId() {
		return proveedorId;
	}

	public String getAdmin() {
		return admin;
	}

	public Instant getFecha() {
		return fecha;
	}

	public String getFactura() {
		return factura;
	}

	public BigDecimal getTotal() {
		return total;
	}

	public String getRegistradoPor() {
		return registradoPor;
	}

	public List<LineaCompra> getLineas() {
		return lineas;
	}
}
