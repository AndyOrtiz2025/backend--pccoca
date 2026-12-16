package gt.pccoca.backend.auth.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Una sesión abierta: dura 8 horas y se cierra a los 60 minutos sin uso. */
@Entity
@Table(name = "sesion")
public class Sesion extends BaseEntity {

	@Column(name = "usuario_id", nullable = false, updatable = false)
	private UUID usuarioId;

	@Column(name = "expires_at", nullable = false, updatable = false)
	private Instant vence;

	@Column(name = "revoked_at")
	private Instant revocada;

	@Column(name = "last_activity_at", nullable = false)
	private Instant ultimaActividad;

	protected Sesion() {
	}

	public Sesion(UUID usuarioId, Instant vence, Instant ahora) {
		this.usuarioId = usuarioId;
		this.vence = vence;
		this.ultimaActividad = ahora;
	}

	public UUID getUsuarioId() {
		return usuarioId;
	}

	public Instant getVence() {
		return vence;
	}

	public Instant getRevocada() {
		return revocada;
	}

	public void revocar(Instant ahora) {
		if (revocada == null) {
			revocada = ahora;
		}
	}

	public Instant getUltimaActividad() {
		return ultimaActividad;
	}
}
