package gt.pccoca.backend.ventas.entity;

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
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Línea del comprobante, con copia del producto de ese día (aunque después le cambien el nombre o
 * el precio) y el costo real de lo que salió, por lotes. El costo nunca va al empleado.
 */
@Entity
@Table(name = "linea_comprobante")
public class LineaComprobante extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "comprobante_id", nullable = false, updatable = false)
	private Comprobante comprobante;

	@Column(nullable = false, updatable = false)
	private int orden;

	@Column(name = "producto_id", nullable = false, updatable = false)
	private UUID productoId;

	@Column(nullable = false, updatable = false, length = 8)
	private String codigo;

	@Column(nullable = false, updatable = false, length = 120)
	private String nombre;

	@Convert(converter = PresentacionBd.class)
	@Column(nullable = false, updatable = false, length = 8)
	private Presentacion presentacion;

	@Column(name = "nombre_paquete", length = 20, updatable = false)
	private String nombrePaquete;

	@Column(name = "nombre_unidad", length = 20, updatable = false)
	private String nombreUnidad;

	@Column(nullable = false, updatable = false)
	private int cantidad;

	@Column(name = "precio_unitario", nullable = false, precision = 12, scale = 2, updatable = false)
	private BigDecimal precioUnitario;

	@Column(nullable = false, precision = 12, scale = 2, updatable = false)
	private BigDecimal subtotal;

	/** Parte del vale que le toca a esta línea. */
	@Column(precision = 12, scale = 2, updatable = false)
	private BigDecimal descuento;

	@Column(name = "costo_unitario", precision = 12, scale = 2, updatable = false)
	private BigDecimal costoUnitario;

	protected LineaComprobante() {
	}

	public LineaComprobante(UUID productoId, String codigo, String nombre, Presentacion presentacion,
			String nombrePaquete, String nombreUnidad, int cantidad, BigDecimal precioUnitario, BigDecimal subtotal,
			BigDecimal costoUnitario) {
		this.productoId = productoId;
		this.codigo = codigo;
		this.nombre = nombre;
		this.presentacion = presentacion;
		this.nombrePaquete = nombrePaquete;
		this.nombreUnidad = nombreUnidad;
		this.cantidad = cantidad;
		this.precioUnitario = precioUnitario;
		this.subtotal = subtotal;
		this.costoUnitario = costoUnitario;
	}

	void asignar(Comprobante comprobante, int orden) {
		this.comprobante = comprobante;
		this.orden = orden;
	}

	public void setDescuento(BigDecimal descuento) {
		this.descuento = descuento;
	}

	public UUID getProductoId() {
		return productoId;
	}

	public String getCodigo() {
		return codigo;
	}

	public String getNombre() {
		return nombre;
	}

	public Presentacion getPresentacion() {
		return presentacion;
	}

	public String getNombrePaquete() {
		return nombrePaquete;
	}

	public String getNombreUnidad() {
		return nombreUnidad;
	}

	public int getCantidad() {
		return cantidad;
	}

	public BigDecimal getPrecioUnitario() {
		return precioUnitario;
	}

	public BigDecimal getSubtotal() {
		return subtotal;
	}

	public BigDecimal getDescuento() {
		return descuento;
	}

	public BigDecimal getCostoUnitario() {
		return costoUnitario;
	}
}
