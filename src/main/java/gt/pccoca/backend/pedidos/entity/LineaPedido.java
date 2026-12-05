package gt.pccoca.backend.pedidos.entity;

import gt.pccoca.backend.inventario.entity.PresentacionBd;
import gt.pccoca.backend.productos.entity.Presentacion;
import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;

/** Un producto del pedido. Sin producto: algo que todavía no tenemos (se crea cuando llega). */
@Entity
@Table(name = "linea_pedido")
public class LineaPedido extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "pedido_id", nullable = false, updatable = false)
	private Pedido pedido;

	@Column(nullable = false)
	private int orden;

	@Column(name = "producto_id")
	private UUID productoId;

	@Column(nullable = false, length = 120)
	private String nombre;

	@Convert(converter = PresentacionBd.class)
	@Column(nullable = false, length = 8)
	private Presentacion presentacion;

	@Column(nullable = false, updatable = false)
	private int cantidad;

	/** Lo que ya vino (buenas + dañadas), sumando todas las revisiones. */
	@Column(nullable = false)
	private int recibidas;

	@Convert(converter = EstadoLineaPedido.ConvertidorBd.class)
	@Column(nullable = false, length = 10)
	private EstadoLineaPedido estado = EstadoLineaPedido.PENDIENTE;

	@Column(name = "movida_a", length = 10)
	private String movidaA;

	protected LineaPedido() {
	}

	public LineaPedido(UUID productoId, String nombre, Presentacion presentacion, int cantidad) {
		this.productoId = productoId;
		this.nombre = nombre;
		this.presentacion = presentacion;
		this.cantidad = cantidad;
	}

	void asignar(Pedido pedido, int orden) {
		this.pedido = pedido;
		this.orden = orden;
	}

	/** Cuánto falta por llegar (0 si ya no se espera). */
	public int faltan() {
		return estado == EstadoLineaPedido.PENDIENTE ? Math.max(0, cantidad - recibidas) : 0;
	}

	/** Llegó un producto que no teníamos: ya se creó, la línea queda con él. */
	public void asignarProducto(UUID productoId, String nombre, Presentacion presentacion) {
		this.productoId = productoId;
		this.nombre = nombre;
		this.presentacion = presentacion;
	}

	/** Vino algo; si ya vino todo (o no se espera el resto), queda completa. */
	public void recibir(int llegaron, boolean noEsperarResto) {
		recibidas += llegaron;
		if (recibidas >= cantidad || noEsperarResto) {
			estado = EstadoLineaPedido.COMPLETA;
		}
	}

	public void cancelar() {
		estado = EstadoLineaPedido.CANCELADA;
	}

	public void mover(String numero) {
		estado = EstadoLineaPedido.MOVIDA;
		movidaA = numero;
	}

	public Pedido getPedido() {
		return pedido;
	}

	public UUID getProductoId() {
		return productoId;
	}

	public String getNombre() {
		return nombre;
	}

	public Presentacion getPresentacion() {
		return presentacion;
	}

	public int getCantidad() {
		return cantidad;
	}

	public int getRecibidas() {
		return recibidas;
	}

	public EstadoLineaPedido getEstado() {
		return estado;
	}

	public String getMovidaA() {
		return movidaA;
	}
}
