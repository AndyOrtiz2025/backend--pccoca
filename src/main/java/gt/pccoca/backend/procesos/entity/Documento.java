package gt.pccoca.backend.procesos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** Requisito del trámite que el cliente dejó (✓) o no (✗) al registrar la entrada. */
@Embeddable
public class Documento {

	@Column(nullable = false, length = 120)
	private String nombre;

	@Column(nullable = false)
	private boolean entregado;

	protected Documento() {
	}

	public Documento(String nombre, boolean entregado) {
		this.nombre = nombre;
		this.entregado = entregado;
	}

	public String getNombre() {
		return nombre;
	}

	public boolean isEntregado() {
		return entregado;
	}
}
