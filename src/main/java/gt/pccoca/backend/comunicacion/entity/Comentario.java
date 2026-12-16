package gt.pccoca.backend.comunicacion.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * Comentario del empleado para Paola u Oscar. No se edita ni se borra; solo pasa de Enviado a
 * Visto (al abrir la bandeja) y a Entendido.
 */
@Entity
@Table(name = "comentario")
public class Comentario extends BaseEntity {

	@Column(nullable = false, updatable = false, length = 6)
	private String para;

	@Column(name = "de_usuario_id", nullable = false, updatable = false)
	private UUID deUsuarioId;

	@Column(name = "de_usuario", nullable = false, updatable = false, length = 20)
	private String deUsuario;

	@Column(nullable = false, updatable = false, length = 60)
	private String de;

	@Column(nullable = false, updatable = false, length = 500)
	private String mensaje;

	@Column(nullable = false, updatable = false)
	private Instant fecha;

	private Instant visto;

	private Instant entendido;

	protected Comentario() {
	}

	public Comentario(String para, UUID deUsuarioId, String deUsuario, String de, String mensaje, Instant fecha) {
		this.para = para;
		this.deUsuarioId = deUsuarioId;
		this.deUsuario = deUsuario;
		this.de = de;
		this.mensaje = mensaje;
		this.fecha = fecha;
	}

	public void entendido(Instant ahora) {
		if (visto == null) {
			visto = ahora;
		}
		if (entendido == null) {
			entendido = ahora;
		}
	}

	public String estado() {
		if (entendido != null) {
			return "entendido";
		}
		return visto != null ? "visto" : "enviado";
	}

	public String getPara() {
		return para;
	}

	public String getDeUsuario() {
		return deUsuario;
	}

	public String getDe() {
		return de;
	}

	public String getMensaje() {
		return mensaje;
	}

	public Instant getFecha() {
		return fecha;
	}

	public Instant getVisto() {
		return visto;
	}

	public Instant getEntendido() {
		return entendido;
	}
}
