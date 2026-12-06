package gt.pccoca.backend.clientes.entity;

import gt.pccoca.backend.shared.Textos;
import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;

/** Cliente frecuente de trámites (solo Paola). Se desactiva, nunca se borra. */
@Entity
@Table(name = "cliente_frecuente")
public class ClienteFrecuente extends BaseEntity {

	@Column(nullable = false, length = 80)
	private String nombre;

	@Column(name = "nombre_normalizado", nullable = false, length = 80)
	private String nombreNormalizado;

	@Column(nullable = false)
	private boolean activo = true;

	/** Última vez que Paola le cambió algo (datos, contraseñas, archivos o notas). */
	@Column(nullable = false)
	private Instant actualizado;

	protected ClienteFrecuente() {
	}

	public ClienteFrecuente(String nombre, Instant ahora) {
		this.nombre = nombre;
		this.nombreNormalizado = Textos.normalizar(nombre);
		this.actualizado = ahora;
	}

	public void renombrar(String nombre, Instant ahora) {
		this.nombre = nombre;
		this.nombreNormalizado = Textos.normalizar(nombre);
		this.actualizado = ahora;
	}

	public void activo(boolean activo, Instant ahora) {
		this.activo = activo;
		this.actualizado = ahora;
	}

	public void tocar(Instant ahora) {
		this.actualizado = ahora;
	}

	public String getNombre() {
		return nombre;
	}

	public boolean isActivo() {
		return activo;
	}

	public Instant getActualizado() {
		return actualizado;
	}
}
