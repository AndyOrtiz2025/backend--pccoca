package gt.pccoca.backend.compras.entity;

import gt.pccoca.backend.inventario.entity.PresentacionBd;
import gt.pccoca.backend.productos.entity.Presentacion;
import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Producto dañado que se le reclama al proveedor (llegó así en una compra; con las devoluciones
 * también los defectuosos de los clientes). Se resuelve con reposición, reembolso o pérdida.
 */
@Entity
@Table(name = "reclamo")
public class Reclamo extends BaseEntity {

	@Column(name = "proveedor_id", nullable = false, updatable = false)
	private UUID proveedorId;

	@Column(nullable = false, updatable = false, length = 6)
	private String admin;

	@Column(name = "compra_id", updatable = false)
	private UUID compraId;

	@Column(name = "devolucion_id", updatable = false)
	private UUID devolucionId;

	@Column(name = "producto_id", nullable = false, updatable = false)
	private UUID productoId;

	@Convert(converter = PresentacionBd.class)
	@Column(nullable = false, updatable = false, length = 8)
	private Presentacion presentacion;

	@Column(nullable = false, updatable = false)
	private int cantidad;

	/** Lo que costó cada uno: para el reembolso y para la pérdida. */
	@Column(name = "costo_unitario", nullable = false, precision = 12, scale = 2, updatable = false)
	private BigDecimal costoUnitario;

	@Column(length = 120, updatable = false)
	private String motivo;

	@Column(nullable = false, updatable = false)
	private Instant fecha;

	@Convert(converter = EstadoReclamo.ConvertidorBd.class)
	@Column(nullable = false, length = 12)
	private EstadoReclamo estado = EstadoReclamo.PENDIENTE;

	@Column(name = "resuelto_fecha")
	private Instant resueltoFecha;

	@Column(name = "resuelto_por", length = 60)
	private String resueltoPor;

	@Column(precision = 12, scale = 2)
	private BigDecimal monto;

	@Column(length = 200)
	private String nota;

	protected Reclamo() {
	}

	public Reclamo(UUID proveedorId, String admin, UUID compraId, UUID productoId, Presentacion presentacion,
			int cantidad, BigDecimal costoUnitario, String motivo, Instant fecha) {
		this.proveedorId = proveedorId;
		this.admin = admin;
		this.compraId = compraId;
		this.productoId = productoId;
		this.presentacion = presentacion;
		this.cantidad = cantidad;
		this.costoUnitario = costoUnitario;
		this.motivo = motivo;
		this.fecha = fecha;
	}

	/** Defectuoso que devolvió un cliente: el reclamo viene de esa devolución. */
	public static Reclamo deDevolucion(UUID proveedorId, String admin, UUID devolucionId, UUID productoId,
			Presentacion presentacion, int cantidad, BigDecimal costoUnitario, String motivo, Instant fecha) {
		Reclamo r = new Reclamo(proveedorId, admin, null, productoId, presentacion, cantidad, costoUnitario, motivo, fecha);
		r.devolucionId = devolucionId;
		return r;
	}

	public void resolver(EstadoReclamo estado, Instant fecha, String por, BigDecimal monto, String nota) {
		this.estado = estado;
		this.resueltoFecha = fecha;
		this.resueltoPor = por;
		this.monto = monto;
		this.nota = nota;
	}

	public UUID getProveedorId() {
		return proveedorId;
	}

	public String getAdmin() {
		return admin;
	}

	public UUID getCompraId() {
		return compraId;
	}

	public UUID getDevolucionId() {
		return devolucionId;
	}

	public UUID getProductoId() {
		return productoId;
	}

	public Presentacion getPresentacion() {
		return presentacion;
	}

	public int getCantidad() {
		return cantidad;
	}

	public BigDecimal getCostoUnitario() {
		return costoUnitario;
	}

	public String getMotivo() {
		return motivo;
	}

	public Instant getFecha() {
		return fecha;
	}

	public EstadoReclamo getEstado() {
		return estado;
	}

	public Instant getResueltoFecha() {
		return resueltoFecha;
	}

	public String getResueltoPor() {
		return resueltoPor;
	}

	public BigDecimal getMonto() {
		return monto;
	}

	public String getNota() {
		return nota;
	}
}
