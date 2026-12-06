package gt.pccoca.backend.clientes.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * Contraseña de una cuenta del cliente (Agencia Virtual SAT, correo…). Se guarda cifrada y solo
 * sale del servidor cuando Paola toca "Mostrar".
 */
@Entity
@Table(name = "contrasena_cliente")
public class ContrasenaCliente extends BaseEntity {

	@Column(name = "cliente_id", nullable = false, updatable = false)
	private UUID clienteId;

	@Column(nullable = false, length = 60)
	private String servicio;

	@Column(length = 80)
	private String usuario;

	@Column(name = "contrasena_cifrada", nullable = false)
	private String contrasenaCifrada;

	@Column(length = 200)
	private String nota;

	@Column(nullable = false)
	private Instant actualizada;

	protected ContrasenaCliente() {
	}

	public ContrasenaCliente(UUID clienteId, String servicio, String usuario, String nota, String cifrada,
			Instant ahora) {
		this.clienteId = clienteId;
		this.servicio = servicio;
		this.usuario = usuario;
		this.nota = nota;
		this.contrasenaCifrada = cifrada;
		this.actualizada = ahora;
	}

	/** {@code cifrada} null: se queda la contraseña que tenía. */
	public void cambiar(String servicio, String usuario, String nota, String cifrada, Instant ahora) {
		this.servicio = servicio;
		this.usuario = usuario;
		this.nota = nota;
		if (cifrada != null) {
			this.contrasenaCifrada = cifrada;
		}
		this.actualizada = ahora;
	}

	public UUID getClienteId() {
		return clienteId;
	}

	public String getServicio() {
		return servicio;
	}

	public String getUsuario() {
		return usuario;
	}

	public String getContrasenaCifrada() {
		return contrasenaCifrada;
	}

	public String getNota() {
		return nota;
	}

	public Instant getActualizada() {
		return actualizada;
	}
}
