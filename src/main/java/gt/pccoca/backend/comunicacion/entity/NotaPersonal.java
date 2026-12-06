package gt.pccoca.backend.comunicacion.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;

/** Nota del block de notas: cada quien (Paola u Oscar) ve solo las suyas. */
@Entity
@Table(name = "nota_personal")
public class NotaPersonal extends BaseEntity {

	@Column(nullable = false, updatable = false, length = 6)
	private String dueno;

	@Column(nullable = false, length = 80)
	private String titulo;

	@Column(nullable = false, length = 2000)
	private String contenido;

	@Column(nullable = false)
	private Instant editada;

	protected NotaPersonal() {
	}

	public NotaPersonal(String dueno, String titulo, String contenido, Instant ahora) {
		this.dueno = dueno;
		this.titulo = titulo;
		this.contenido = contenido;
		this.editada = ahora;
	}

	public void editar(String titulo, String contenido, Instant ahora) {
		this.titulo = titulo;
		this.contenido = contenido;
		this.editada = ahora;
	}

	public String getDueno() {
		return dueno;
	}

	public String getTitulo() {
		return titulo;
	}

	public String getContenido() {
		return contenido;
	}

	public Instant getEditada() {
		return editada;
	}
}
