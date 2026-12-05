package gt.pccoca.backend.auth.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Enlace de "Olvidé mi contraseña". Solo se guarda el hash del token, nunca el token. */
@Entity
@Table(name = "restablecer_contrasena")
public class RestablecerContrasena extends BaseEntity {

	@Column(name = "usuario_id", nullable = false, updatable = false)
	private UUID usuarioId;

	@Column(name = "token_hash", nullable = false, updatable = false, length = 64)
	private String tokenHash;

	@Column(name = "expires_at", nullable = false, updatable = false)
	private Instant vence;

	@Column(name = "used_at")
	private Instant usado;

	@Column(name = "superseded_at")
	private Instant anulado;

	protected RestablecerContrasena() {
	}

	public RestablecerContrasena(UUID usuarioId, String tokenHash, Instant vence) {
		this.usuarioId = usuarioId;
		this.tokenHash = tokenHash;
		this.vence = vence;
	}

	/** Sirve si no se ha usado, no lo anuló otro enlace y no ha vencido. */
	public boolean sirve(Instant ahora) {
		return usado == null && anulado == null && ahora.isBefore(vence);
	}

	public void marcarUsado(Instant ahora) {
		usado = ahora;
	}

	public UUID getUsuarioId() {
		return usuarioId;
	}
}
