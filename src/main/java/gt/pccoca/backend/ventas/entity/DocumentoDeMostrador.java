package gt.pccoca.backend.ventas.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import java.time.Instant;
import java.util.UUID;

/** Lo común de un documento que hace el empleado en el mostrador (comprobante, devolución). */
@MappedSuperclass
public abstract class DocumentoDeMostrador extends BaseEntity {

	@Column(nullable = false, updatable = false, length = 12)
	private String numero;

	@Column(nullable = false, updatable = false)
	private Instant fecha;

	@Column(name = "usuario_id", nullable = false, updatable = false)
	private UUID usuarioId;

	/** Usuario que lo hizo (con él cada empleado ve lo suyo). */
	@Column(nullable = false, updatable = false, length = 20)
	private String usuario;

	/** "Atendió: Carlos" (copia del nombre de ese día). */
	@Column(nullable = false, updatable = false, length = 60)
	private String atendio;

	protected DocumentoDeMostrador() {
	}

	protected DocumentoDeMostrador(String numero, Instant fecha, UUID usuarioId, String usuario, String atendio) {
		this.numero = numero;
		this.fecha = fecha;
		this.usuarioId = usuarioId;
		this.usuario = usuario;
		this.atendio = atendio;
	}

	public String getNumero() {
		return numero;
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

	public String getAtendio() {
		return atendio;
	}
}
