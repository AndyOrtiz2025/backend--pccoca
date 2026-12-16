package gt.pccoca.backend.ventas.entity;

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
 * Comprobante de venta interno (consumidor final, sin NIT). El número es correlativo y no se
 * repite; no es factura de la SAT. Nunca se modifica: las devoluciones van aparte.
 */
@Entity
@Table(name = "comprobante")
public class Comprobante extends DocumentoDeMostrador {

	/** Antes del vale; solo si hubo vale. */
	@Column(precision = 12, scale = 2, updatable = false)
	private BigDecimal subtotal;

	@Column(name = "vale_monto", precision = 12, scale = 2, updatable = false)
	private BigDecimal valeMonto;

	@Column(name = "vale_autorizo", length = 10, updatable = false)
	private String valeAutorizo;

	@Column(name = "vale_motivo", length = 150, updatable = false)
	private String valeMotivo;

	/** Lo que pagó el cliente. */
	@Column(nullable = false, precision = 12, scale = 2, updatable = false)
	private BigDecimal total;

	@OneToMany(mappedBy = "comprobante", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("orden")
	private List<LineaComprobante> lineas = new ArrayList<>();

	protected Comprobante() {
	}

	public Comprobante(String numero, Instant fecha, UUID usuarioId, String usuario, String atendio) {
		super(numero, fecha, usuarioId, usuario, atendio);
	}

	public void agregar(LineaComprobante linea) {
		linea.asignar(this, lineas.size());
		lineas.add(linea);
	}

	public void cerrar(BigDecimal total, BigDecimal subtotal, BigDecimal valeMonto, String valeAutorizo,
			String valeMotivo) {
		this.total = total;
		this.subtotal = subtotal;
		this.valeMonto = valeMonto;
		this.valeAutorizo = valeAutorizo;
		this.valeMotivo = valeMotivo;
	}

	public BigDecimal getSubtotal() {
		return subtotal;
	}

	public BigDecimal getValeMonto() {
		return valeMonto;
	}

	public String getValeAutorizo() {
		return valeAutorizo;
	}

	public String getValeMotivo() {
		return valeMotivo;
	}

	public BigDecimal getTotal() {
		return total;
	}

	public List<LineaComprobante> getLineas() {
		return lineas;
	}
}
