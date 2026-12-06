package gt.pccoca.backend.catalogos.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/** Variante con precio fijo de un servicio (Office "6 meses" Q 150, "1 año" Q 250). */
@Entity
@Table(name = "opcion_servicio")
public class OpcionServicio extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "servicio_id", nullable = false, updatable = false)
	private Servicio servicio;

	@Column(nullable = false)
	private int orden;

	@Column(nullable = false, length = 40)
	private String nombre;

	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal precio;

	protected OpcionServicio() {
	}

	OpcionServicio(Servicio servicio, String nombre, BigDecimal precio) {
		this.servicio = servicio;
		this.nombre = nombre;
		this.precio = precio;
	}

	void actualizar(int orden, String nombre, BigDecimal precio) {
		this.orden = orden;
		this.nombre = nombre;
		this.precio = precio;
	}

	public String getNombre() {
		return nombre;
	}

	public BigDecimal getPrecio() {
		return precio;
	}
}
