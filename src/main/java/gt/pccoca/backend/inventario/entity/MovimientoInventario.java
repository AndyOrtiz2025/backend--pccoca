package gt.pccoca.backend.inventario.entity;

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
 * Una línea del historial de stock (kardex): qué pasó, cuánto cambió y cómo quedó el stock.
 * "Unidades" son las sueltas (o el disponible en los simples); "paquetes", las cajas cerradas.
 */
@Entity
@Table(name = "movimiento_inventario")
public class MovimientoInventario extends BaseEntity {

	@Column(name = "producto_id", nullable = false, updatable = false)
	private UUID productoId;

	@Column(nullable = false, updatable = false)
	private Instant fecha;

	@Convert(converter = TipoMovimiento.ConvertidorBd.class)
	@Column(nullable = false, updatable = false, length = 16)
	private TipoMovimiento tipo;

	@Column(length = 200, updatable = false)
	private String detalle;

	@Convert(converter = PresentacionBd.class)
	@Column(nullable = false, updatable = false, length = 8)
	private Presentacion presentacion;

	@Column(nullable = false, updatable = false)
	private int cantidad;

	@Column(name = "cambio_unidades", nullable = false, updatable = false)
	private int cambioUnidades;

	@Column(name = "cambio_paquetes", nullable = false, updatable = false)
	private int cambioPaquetes;

	@Column(name = "despues_unidades", nullable = false, updatable = false)
	private int despuesUnidades;

	@Column(name = "despues_paquetes", nullable = false, updatable = false)
	private int despuesPaquetes;

	/** Costo real de lo que salió (por lotes), para la ganancia de los reportes. */
	@Column(name = "costo_unitario", precision = 12, scale = 2, updatable = false)
	private BigDecimal costoUnitario;

	@Column(name = "usuario_id", nullable = false, updatable = false)
	private UUID usuarioId;

	@Column(name = "registrado_por", nullable = false, updatable = false, length = 60)
	private String registradoPor;

	protected MovimientoInventario() {
	}

	public MovimientoInventario(UUID productoId, Instant fecha, TipoMovimiento tipo, String detalle,
			Presentacion presentacion, int cantidad, int cambioUnidades, int cambioPaquetes, int despuesUnidades,
			int despuesPaquetes, BigDecimal costoUnitario, UUID usuarioId, String registradoPor) {
		this.productoId = productoId;
		this.fecha = fecha;
		this.tipo = tipo;
		this.detalle = detalle;
		this.presentacion = presentacion;
		this.cantidad = cantidad;
		this.cambioUnidades = cambioUnidades;
		this.cambioPaquetes = cambioPaquetes;
		this.despuesUnidades = despuesUnidades;
		this.despuesPaquetes = despuesPaquetes;
		this.costoUnitario = costoUnitario;
		this.usuarioId = usuarioId;
		this.registradoPor = registradoPor;
	}

	public UUID getProductoId() {
		return productoId;
	}

	public Instant getFecha() {
		return fecha;
	}

	public TipoMovimiento getTipo() {
		return tipo;
	}

	public String getDetalle() {
		return detalle;
	}

	public Presentacion getPresentacion() {
		return presentacion;
	}

	public int getCantidad() {
		return cantidad;
	}

	public int getCambioUnidades() {
		return cambioUnidades;
	}

	public int getCambioPaquetes() {
		return cambioPaquetes;
	}

	public int getDespuesUnidades() {
		return despuesUnidades;
	}

	public int getDespuesPaquetes() {
		return despuesPaquetes;
	}

	public BigDecimal getCostoUnitario() {
		return costoUnitario;
	}

	public String getRegistradoPor() {
		return registradoPor;
	}
}
