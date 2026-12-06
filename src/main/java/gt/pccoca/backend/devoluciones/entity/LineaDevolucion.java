package gt.pccoca.backend.devoluciones.entity;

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
 * Una línea de la devolución: algo que el cliente devolvió ({@code estado} lleno) o algo que se
 * llevó a cambio ({@code estado} null), con copia del producto de ese día.
 */
@Entity
@Table(name = "linea_devolucion")
public class LineaDevolucion extends BaseEntity {

	public static final String DEVUELTO = "devuelto";
	public static final String LLEVO = "llevo";

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "devolucion_id", nullable = false, updatable = false)
	private Devolucion devolucion;

	@Column(nullable = false, updatable = false, length = 8)
	private String lado;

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

	@Convert(converter = EstadoDevuelto.ConvertidorBd.class)
	@Column(length = 12, updatable = false)
	private EstadoDevuelto estado;

	@Column(length = 120, updatable = false)
	private String nota;

	/** Lo que se llevó: costo real por lotes (para la ganancia del reporte). Nunca va al empleado. */
	@Column(name = "costo_unitario", precision = 12, scale = 2)
	private BigDecimal costoUnitario;

	protected LineaDevolucion() {
	}

	public LineaDevolucion(String lado, UUID productoId, String codigo, String nombre, Presentacion presentacion,
			String nombrePaquete, String nombreUnidad, int cantidad, BigDecimal precioUnitario, BigDecimal subtotal,
			EstadoDevuelto estado, String nota) {
		this.lado = lado;
		this.productoId = productoId;
		this.codigo = codigo;
		this.nombre = nombre;
		this.presentacion = presentacion;
		this.nombrePaquete = nombrePaquete;
		this.nombreUnidad = nombreUnidad;
		this.cantidad = cantidad;
		this.precioUnitario = precioUnitario;
		this.subtotal = subtotal;
		this.estado = estado;
		this.nota = nota;
	}

	void asignar(Devolucion devolucion, int orden) {
		this.devolucion = devolucion;
		this.orden = orden;
	}

	public boolean esDevuelto() {
		return DEVUELTO.equals(lado);
	}

	public void setCostoUnitario(BigDecimal costoUnitario) {
		this.costoUnitario = costoUnitario;
	}

	public Devolucion getDevolucion() {
		return devolucion;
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

	public EstadoDevuelto getEstado() {
		return estado;
	}

	public String getNota() {
		return nota;
	}

	public BigDecimal getCostoUnitario() {
		return costoUnitario;
	}
}
