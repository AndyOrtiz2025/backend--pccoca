package gt.pccoca.backend.clientes.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;

/** Dato libre del cliente: Paola decide qué guardar ("DPI", "Teléfono", "Contador"…). */
@Entity
@Table(name = "dato_cliente")
public class DatoCliente extends BaseEntity {

	@Column(name = "cliente_id", nullable = false, updatable = false)
	private UUID clienteId;

	@Column(nullable = false, length = 40)
	private String nombre;

	@Column(nullable = false, length = 120)
	private String valor;

	protected DatoCliente() {
	}

	public DatoCliente(UUID clienteId, String nombre, String valor) {
		this.clienteId = clienteId;
		this.nombre = nombre;
		this.valor = valor;
	}

	public void cambiar(String nombre, String valor) {
		this.nombre = nombre;
		this.valor = valor;
	}

	public UUID getClienteId() {
		return clienteId;
	}

	public String getNombre() {
		return nombre;
	}

	public String getValor() {
		return valor;
	}
}
