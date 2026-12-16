package gt.pccoca.backend.procesos.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * Nota de un trámite o servicio, como una conversación entre Paola u Oscar y el mostrador. Cada
 * quien puede corregir las suyas (queda "editada").
 */
@Entity
@Table(name = "nota_proceso")
public class NotaProceso extends BaseEntity {

	@Column(name = "proceso_id", nullable = false, updatable = false)
	private UUID procesoId;

	@Column(nullable = false, updatable = false)
	private Instant fecha;

	@Column(name = "usuario_id", nullable = false, updatable = false)
	private UUID usuarioId;

	/** Usuario que la escribió (el front lo compara con la sesión para mostrar "editar"). */
	@Column(nullable = false, updatable = false, length = 20)
	private String usuario;

	@Column(nullable = false, updatable = false, length = 60)
	private String autor;

	@Column(name = "del_mostrador", nullable = false, updatable = false)
	private boolean delMostrador;

	@Column(nullable = false, length = 500)
	private String texto;

	private Instant editada;

	protected NotaProceso() {
	}

	public NotaProceso(UUID procesoId, Instant fecha, UUID usuarioId, String usuario, String autor,
			boolean delMostrador, String texto) {
		this.procesoId = procesoId;
		this.fecha = fecha;
		this.usuarioId = usuarioId;
		this.usuario = usuario;
		this.autor = autor;
		this.delMostrador = delMostrador;
		this.texto = texto;
	}

	public void editar(String texto, Instant fecha) {
		this.texto = texto;
		this.editada = fecha;
	}

	public UUID getProcesoId() {
		return procesoId;
	}

	public Instant getFecha() {
		return fecha;
	}

	public UUID getUsuarioId() {
		return usuarioId;
	}

	public String getUsuario() {
		return usuario;
	}

	public String getAutor() {
		return autor;
	}

	public boolean isDelMostrador() {
		return delMostrador;
	}

	public String getTexto() {
		return texto;
	}

	public Instant getEditada() {
		return editada;
	}
}
