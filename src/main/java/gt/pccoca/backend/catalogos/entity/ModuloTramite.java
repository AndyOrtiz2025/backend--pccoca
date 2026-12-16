package gt.pccoca.backend.catalogos.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Pestaña del catálogo de trámites (SAT, CGC, RENAP, Otros… Paola puede crear más). */
@Entity
@Table(name = "modulo_tramite")
public class ModuloTramite extends BaseEntity {

	@Column(nullable = false, length = 30)
	private String nombre;

	@Column(nullable = false)
	private int orden;

	protected ModuloTramite() {
	}

	public ModuloTramite(String nombre, int orden) {
		this.nombre = nombre;
		this.orden = orden;
	}

	public void setNombre(String nombre) {
		this.nombre = nombre;
	}

	public void setOrden(int orden) {
		this.orden = orden;
	}

	public String getNombre() {
		return nombre;
	}

	public int getOrden() {
		return orden;
	}
}
