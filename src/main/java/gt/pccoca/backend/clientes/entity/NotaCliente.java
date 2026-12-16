package gt.pccoca.backend.clientes.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Nota de Paola sobre el cliente; si la corrige queda "editada". */
@Entity
@Table(name = "nota_cliente")
public class NotaCliente extends BaseEntity {

	@Column(name = "cliente_id", nullable = false, updatable = false)
	private UUID clienteId;

	@Column(nullable = false, length = 500)
	private String texto;

	@Column(nullable = false, updatable = false)
	private Instant fecha;

	private Instant editada;

	protected NotaCliente() {
	}

	public NotaCliente(UUID clienteId, String texto, Instant fecha) {
		this.clienteId = clienteId;
		this.texto = texto;
		this.fecha = fecha;
	}

	public void editar(String texto, Instant ahora) {
		this.texto = texto;
		this.editada = ahora;
	}

	public UUID getClienteId() {
		return clienteId;
	}

	public String getTexto() {
		return texto;
	}

	public Instant getFecha() {
		return fecha;
	}

	public Instant getEditada() {
		return editada;
	}
}
