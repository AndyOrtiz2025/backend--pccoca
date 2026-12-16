package gt.pccoca.backend.pendientes.entity;

import gt.pccoca.backend.shared.money.Dinero;
import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Lo que se llevó fiado: un producto (descontó stock) o algo libre ("Impresiones a color"). El
 * precio es el del día en que se lo llevó y no cambia aunque el producto suba o baje.
 */
@Entity
@Table(name = "cargo")
public class Cargo extends BaseEntity {

	@Column(name = "cuenta_id", nullable = false, updatable = false)
	private UUID cuentaId;

	@Column(nullable = false, updatable = false)
	private Instant fecha;

	@Column(name = "producto_id", updatable = false)
	private UUID productoId;

	@Column(nullable = false, length = 150)
	private String descripcion;

	@Column(nullable = false)
	private int cantidad;

	@Column(name = "precio_unitario", nullable = false, precision = 12, scale = 2)
	private BigDecimal precioUnitario;

	/** Organizaciones: qué persona se lo llevó. */
	@Column(name = "llevado_por", length = 100)
	private String llevadoPor;

	@Column(length = 500)
	private String nota;

	@Column(name = "registrado_por", nullable = false, updatable = false, length = 60)
	private String registradoPor;

	/** El pago de "Pagar seleccionados" que lo cerró. */
	@Column(name = "pago_id")
	private UUID pagoId;

	@Column(name = "editado_por", length = 60)
	private String editadoPor;

	@Column(name = "editado_fecha")
	private Instant editadoFecha;

	/** Producto: costo real por lotes (para la ganancia del reporte). Nunca va al empleado. */
	@Column(name = "costo_unitario", precision = 12, scale = 2)
	private BigDecimal costoUnitario;

	/** Lo que quedó debiendo de un trámite o servicio entregado. */
	@Column(name = "proceso_id", updatable = false)
	private UUID procesoId;

	protected Cargo() {
	}

	public Cargo(UUID cuentaId, Instant fecha, UUID productoId, String registradoPor) {
		this.cuentaId = cuentaId;
		this.fecha = fecha;
		this.productoId = productoId;
		this.registradoPor = registradoPor;
	}

	public void datos(String descripcion, int cantidad, BigDecimal precioUnitario, String llevadoPor, String nota) {
		this.descripcion = descripcion;
		this.cantidad = cantidad;
		this.precioUnitario = precioUnitario;
		this.llevadoPor = llevadoPor;
		this.nota = nota;
	}

	public void editado(String por, Instant fecha) {
		this.editadoPor = por;
		this.editadoFecha = fecha;
	}

	public void pagado(UUID pagoId) {
		this.pagoId = pagoId;
	}

	public UUID getProcesoId() {
		return procesoId;
	}

	public void setProcesoId(UUID procesoId) {
		this.procesoId = procesoId;
	}

	public void setCostoUnitario(BigDecimal costoUnitario) {
		this.costoUnitario = costoUnitario;
	}

	public BigDecimal total() {
		return Dinero.multiplicar(precioUnitario, cantidad);
	}

	public UUID getCuentaId() {
		return cuentaId;
	}

	public Instant getFecha() {
		return fecha;
	}

	public UUID getProductoId() {
		return productoId;
	}

	public String getDescripcion() {
		return descripcion;
	}

	public int getCantidad() {
		return cantidad;
	}

	public BigDecimal getPrecioUnitario() {
		return precioUnitario;
	}

	public String getLlevadoPor() {
		return llevadoPor;
	}

	public String getNota() {
		return nota;
	}

	public String getRegistradoPor() {
		return registradoPor;
	}

	public UUID getPagoId() {
		return pagoId;
	}

	public String getEditadoPor() {
		return editadoPor;
	}

	public Instant getEditadoFecha() {
		return editadoFecha;
	}

	public BigDecimal getCostoUnitario() {
		return costoUnitario;
	}
}
