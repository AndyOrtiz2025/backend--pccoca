package gt.pccoca.backend.procesos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Última vez que Paola u Oscar vaciaron su historial. */
@Entity
@Table(name = "historial_vaciado")
public class HistorialVaciado {

	@Id
	@Column(length = 6)
	private String rol;

	@Column(nullable = false)
	private Instant fecha;

	protected HistorialVaciado() {
	}

	public HistorialVaciado(String rol, Instant fecha) {
		this.rol = rol;
		this.fecha = fecha;
	}

	public void setFecha(Instant fecha) {
		this.fecha = fecha;
	}

	public Instant getFecha() {
		return fecha;
	}
}
