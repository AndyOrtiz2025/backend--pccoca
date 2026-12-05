package gt.pccoca.backend.pedidos.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Pedido al proveedor: la lista de lo que se va a pedir, que luego se revisa al llegar. Es de
 * quien lo administra (Paola u Oscar); el número (P-0001) es uno solo para los dos.
 */
@Entity
@Table(name = "pedido")
public class Pedido extends BaseEntity {

	@Column(nullable = false, updatable = false, length = 10)
	private String numero;

	@Column(name = "proveedor_id", nullable = false, updatable = false)
	private UUID proveedorId;

	@Column(nullable = false, updatable = false, length = 6)
	private String admin;

	@Column(nullable = false, updatable = false)
	private Instant fecha;

	@Column(name = "usuario_id", nullable = false, updatable = false)
	private UUID usuarioId;

	@Column(name = "creado_por", nullable = false, updatable = false, length = 60)
	private String creadoPor;

	@Column(length = 300)
	private String notas;

	@OneToMany(mappedBy = "pedido", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("orden")
	private List<LineaPedido> lineas = new ArrayList<>();

	@OneToMany(mappedBy = "pedido", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("orden")
	private List<RecepcionPedido> recepciones = new ArrayList<>();

	protected Pedido() {
	}

	public Pedido(String numero, UUID proveedorId, String admin, Instant fecha, UUID usuarioId, String creadoPor) {
		this.numero = numero;
		this.proveedorId = proveedorId;
		this.admin = admin;
		this.fecha = fecha;
		this.usuarioId = usuarioId;
		this.creadoPor = creadoPor;
	}

	/** Las líneas nuevas van al final; las que ya no están pendientes se conservan (historial). */
	public void reemplazarPendientes(List<LineaPedido> nuevas) {
		lineas.removeIf(l -> l.getEstado() == EstadoLineaPedido.PENDIENTE);
		for (int i = 0; i < lineas.size(); i++) {
			lineas.get(i).asignar(this, i);
		}
		nuevas.forEach(this::agregar);
	}

	public void agregar(LineaPedido linea) {
		linea.asignar(this, lineas.isEmpty() ? 0 : lineas.size());
		lineas.add(linea);
	}

	public void agregar(RecepcionPedido recepcion) {
		recepcion.asignar(this, recepciones.size());
		recepciones.add(recepcion);
	}

	public EstadoPedido estado() {
		boolean algoLlego = lineas.stream().anyMatch(l -> l.getRecibidas() > 0);
		boolean seEspera = lineas.stream().anyMatch(l -> l.getEstado() == EstadoLineaPedido.PENDIENTE);
		if (seEspera) {
			return algoLlego ? EstadoPedido.PARCIAL : EstadoPedido.PENDIENTE;
		}
		return algoLlego ? EstadoPedido.RECIBIDO : EstadoPedido.CANCELADO;
	}

	public int porLlegar() {
		return (int) lineas.stream().filter(l -> l.faltan() > 0).count();
	}

	public void setNotas(String notas) {
		this.notas = notas;
	}

	public String getNumero() {
		return numero;
	}

	public UUID getProveedorId() {
		return proveedorId;
	}

	public String getAdmin() {
		return admin;
	}

	public Instant getFecha() {
		return fecha;
	}

	public String getCreadoPor() {
		return creadoPor;
	}

	public String getNotas() {
		return notas;
	}

	public List<LineaPedido> getLineas() {
		return lineas;
	}

	public List<RecepcionPedido> getRecepciones() {
		return recepciones;
	}
}
