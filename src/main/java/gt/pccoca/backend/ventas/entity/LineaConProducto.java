package gt.pccoca.backend.ventas.entity;

import gt.pccoca.backend.inventario.entity.PresentacionBd;
import gt.pccoca.backend.productos.entity.Presentacion;
import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.MappedSuperclass;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Lo común de una línea con copia del producto de ese día (comprobante, devolución): aunque
 * después le cambien el nombre o el precio, el documento sigue diciendo lo que fue.
 */
@MappedSuperclass
public abstract class LineaConProducto extends BaseEntity {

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

	/** Costo real de lo que salió, por lotes. Nunca va al empleado. */
	@Column(name = "costo_unitario", precision = 12, scale = 2)
	private BigDecimal costoUnitario;

	/** Los datos que se copian del producto. */
	public record Copia(UUID productoId, String codigo, String nombre, Presentacion presentacion, String nombrePaquete,
			String nombreUnidad, int cantidad, BigDecimal precioUnitario, BigDecimal subtotal) {
	}

	protected LineaConProducto() {
	}

	protected LineaConProducto(Copia c) {
		this.productoId = c.productoId();
		this.codigo = c.codigo();
		this.nombre = c.nombre();
		this.presentacion = c.presentacion();
		this.nombrePaquete = c.nombrePaquete();
		this.nombreUnidad = c.nombreUnidad();
		this.cantidad = c.cantidad();
		this.precioUnitario = c.precioUnitario();
		this.subtotal = c.subtotal();
	}

	public void setCostoUnitario(BigDecimal costoUnitario) {
		this.costoUnitario = costoUnitario;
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

	public BigDecimal getCostoUnitario() {
		return costoUnitario;
	}
}
