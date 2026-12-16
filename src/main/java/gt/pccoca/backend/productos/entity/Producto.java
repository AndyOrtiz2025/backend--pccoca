package gt.pccoca.backend.productos.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.BatchSize;

/**
 * Producto. Si {@code unidadesPorPaquete} no es null, viene en caja/paquete/rollo (fraccionable):
 * el stock son {@code stockPaquetes} cerrados + {@code stockSueltas} a la venta. Si no, es
 * simple y el stock es {@code stockDisponible}.
 */
@Entity
@Table(name = "producto")
public class Producto extends BaseEntity {

	@Column(nullable = false, length = 8)
	private String codigo;

	@Column(name = "codigo_barras", nullable = false, length = 32)
	private String codigoBarras;

	@Column(nullable = false, length = 120)
	private String nombre;

	@Column(length = 500)
	private String descripcion;

	@Convert(converter = Categoria.ConvertidorBd.class)
	@Column(nullable = false, updatable = false, length = 12)
	private Categoria categoria;

	@Column(length = 60)
	private String subcategoria;

	@Column(name = "nombre_unidad", length = 20)
	private String nombreUnidad;

	@Column(name = "imagen_id")
	private UUID imagenId;

	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal precio;

	/** Costo por unidad = el de la última compra. Dato sensible. */
	@Column(precision = 12, scale = 2)
	private BigDecimal costo;

	@Column(name = "mayoreo_desde")
	private Integer mayoreoDesde;

	@Column(name = "mayoreo_precio", precision = 12, scale = 2)
	private BigDecimal mayoreoPrecio;

	@Column(name = "aplica_consumo_interno", nullable = false)
	private boolean aplicaConsumoInterno;

	@Column(name = "unidades_por_paquete")
	private Integer unidadesPorPaquete;

	@Column(name = "nombre_paquete", length = 20)
	private String nombrePaquete;

	@Column(name = "vende_caja")
	private Boolean vendeCaja;

	@Column(name = "precio_paquete", precision = 12, scale = 2)
	private BigDecimal precioPaquete;

	@Column(name = "mayoreo_paquete_desde")
	private Integer mayoreoPaqueteDesde;

	@Column(name = "mayoreo_paquete_precio", precision = 12, scale = 2)
	private BigDecimal mayoreoPaquetePrecio;

	@Column(name = "costo_paquete", precision = 12, scale = 2)
	private BigDecimal costoPaquete;

	@Column(name = "codigo_barras_paquete", length = 32)
	private String codigoBarrasPaquete;

	@Column(name = "stock_disponible", nullable = false)
	private int stockDisponible;

	@Column(name = "stock_paquetes", nullable = false)
	private int stockPaquetes;

	@Column(name = "stock_sueltas", nullable = false)
	private int stockSueltas;

	@Column(name = "alerta_bajo", nullable = false)
	private int alertaBajo = 7;

	@Column(name = "alerta_medio", nullable = false)
	private int alertaMedio = 20;

	@Column(name = "proveedor_id")
	private UUID proveedorId;

	@Column(nullable = false)
	private boolean activo = true;

	@Column(name = "programado_precio", precision = 12, scale = 2)
	private BigDecimal programadoPrecio;

	@Column(name = "programado_precio_paquete", precision = 12, scale = 2)
	private BigDecimal programadoPrecioPaquete;

	@Column(name = "programado_fecha")
	private Instant programadoFecha;

	@Column(name = "programado_por", length = 60)
	private String programadoPor;

	/** Último precio programado que entró solo (para avisar a Paola u Oscar). */
	@Column(name = "precio_aplicado_fecha")
	private Instant precioAplicadoFecha;

	@Column(name = "precio_aplicado", precision = 12, scale = 2)
	private BigDecimal precioAplicado;

	@Column(name = "precio_aplicado_paquete", precision = 12, scale = 2)
	private BigDecimal precioAplicadoPaquete;

	/** Unidades de compras anteriores a otro costo, las más viejas primero. */
	@ElementCollection
	@CollectionTable(name = "lote", joinColumns = @JoinColumn(name = "producto_id"))
	@OrderColumn(name = "orden")
	@BatchSize(size = 100)
	private List<Lote> lotes = new ArrayList<>();

	protected Producto() {
	}

	public Producto(Categoria categoria) {
		this.categoria = categoria;
	}

	// ─── Reglas del stock (iguales a lib/reglas/inventario.ts del front) ───

	public boolean esFraccionable() {
		return unidadesPorPaquete != null;
	}

	/** ¿Se vende la caja completa? (lápices: sí; Resistol: no, la caja solo se guarda en bodega). */
	public boolean seVendeLaCaja() {
		return esFraccionable() && !Boolean.FALSE.equals(vendeCaja);
	}

	/** Todas las unidades (en el estante y en cajas cerradas). */
	public int unidadesTotales() {
		return esFraccionable() ? stockPaquetes * unidadesPorPaquete + stockSueltas : stockDisponible;
	}

	/** Si la caja no se vende, solo lo abierto en el estante; si no, todo. */
	public int unidadesALaVenta() {
		return esFraccionable() && !seVendeLaCaja() ? stockSueltas : unidadesTotales();
	}

	/** Semáforo con lo que hay a la venta. */
	public NivelStock nivel() {
		return NivelStock.de(unidadesALaVenta(), alertaBajo, alertaMedio);
	}

	/** Semáforo para pedir al proveedor: cuenta también las cajas de bodega. */
	public NivelStock nivelParaPedir() {
		return NivelStock.de(unidadesTotales(), alertaBajo, alertaMedio);
	}

	/** Unidades que quedan de compras anteriores. */
	public int unidadesAnteriores() {
		return lotes.stream().mapToInt(Lote::getUnidades).sum();
	}

	/** Unidades de una cantidad en esa presentación (1 caja de 24 = 24). */
	public int enUnidades(Presentacion presentacion, int cantidad) {
		return presentacion == Presentacion.PAQUETE ? cantidad * (esFraccionable() ? unidadesPorPaquete : 1) : cantidad;
	}

	/** "Caja", "Rollo"…; "Paquete" si no tiene nombre. */
	public String nombreDelPaquete() {
		return nombrePaquete == null || nombrePaquete.isBlank() ? "Paquete" : nombrePaquete;
	}

	public boolean tienePrecioProgramado() {
		return programadoFecha != null;
	}

	/** Entró el precio programado: queda anotado para el aviso. */
	public void registrarPrecioAplicado(BigDecimal precioUnidad, BigDecimal precioCaja, Instant fecha) {
		this.precioAplicado = precioUnidad;
		this.precioAplicadoPaquete = precioCaja;
		this.precioAplicadoFecha = fecha;
	}

	public Instant getPrecioAplicadoFecha() {
		return precioAplicadoFecha;
	}

	public BigDecimal getPrecioAplicado() {
		return precioAplicado;
	}

	public BigDecimal getPrecioAplicadoPaquete() {
		return precioAplicadoPaquete;
	}

	public void quitarPrecioProgramado() {
		programadoPrecio = null;
		programadoPrecioPaquete = null;
		programadoFecha = null;
		programadoPor = null;
	}

	// ─── Getters y setters ───

	public String getCodigo() {
		return codigo;
	}

	public void setCodigo(String codigo) {
		this.codigo = codigo;
	}

	public String getCodigoBarras() {
		return codigoBarras;
	}

	public void setCodigoBarras(String codigoBarras) {
		this.codigoBarras = codigoBarras;
	}

	public String getNombre() {
		return nombre;
	}

	public void setNombre(String nombre) {
		this.nombre = nombre;
	}

	public String getDescripcion() {
		return descripcion;
	}

	public void setDescripcion(String descripcion) {
		this.descripcion = descripcion;
	}

	public Categoria getCategoria() {
		return categoria;
	}

	public String getSubcategoria() {
		return subcategoria;
	}

	public void setSubcategoria(String subcategoria) {
		this.subcategoria = subcategoria;
	}

	public String getNombreUnidad() {
		return nombreUnidad;
	}

	public void setNombreUnidad(String nombreUnidad) {
		this.nombreUnidad = nombreUnidad;
	}

	public UUID getImagenId() {
		return imagenId;
	}

	public void setImagenId(UUID imagenId) {
		this.imagenId = imagenId;
	}

	public BigDecimal getPrecio() {
		return precio;
	}

	public void setPrecio(BigDecimal precio) {
		this.precio = precio;
	}

	public BigDecimal getCosto() {
		return costo;
	}

	public void setCosto(BigDecimal costo) {
		this.costo = costo;
	}

	public Integer getMayoreoDesde() {
		return mayoreoDesde;
	}

	public BigDecimal getMayoreoPrecio() {
		return mayoreoPrecio;
	}

	public void setMayoreo(Integer desde, BigDecimal precio) {
		this.mayoreoDesde = desde;
		this.mayoreoPrecio = precio;
	}

	public boolean isAplicaConsumoInterno() {
		return aplicaConsumoInterno;
	}

	public void setAplicaConsumoInterno(boolean aplicaConsumoInterno) {
		this.aplicaConsumoInterno = aplicaConsumoInterno;
	}

	public Integer getUnidadesPorPaquete() {
		return unidadesPorPaquete;
	}

	public void setUnidadesPorPaquete(Integer unidadesPorPaquete) {
		this.unidadesPorPaquete = unidadesPorPaquete;
	}

	public String getNombrePaquete() {
		return nombrePaquete;
	}

	public void setNombrePaquete(String nombrePaquete) {
		this.nombrePaquete = nombrePaquete;
	}

	public Boolean getVendeCaja() {
		return vendeCaja;
	}

	public void setVendeCaja(Boolean vendeCaja) {
		this.vendeCaja = vendeCaja;
	}

	public BigDecimal getPrecioPaquete() {
		return precioPaquete;
	}

	public void setPrecioPaquete(BigDecimal precioPaquete) {
		this.precioPaquete = precioPaquete;
	}

	public Integer getMayoreoPaqueteDesde() {
		return mayoreoPaqueteDesde;
	}

	public BigDecimal getMayoreoPaquetePrecio() {
		return mayoreoPaquetePrecio;
	}

	public void setMayoreoPaquete(Integer desde, BigDecimal precio) {
		this.mayoreoPaqueteDesde = desde;
		this.mayoreoPaquetePrecio = precio;
	}

	public BigDecimal getCostoPaquete() {
		return costoPaquete;
	}

	public void setCostoPaquete(BigDecimal costoPaquete) {
		this.costoPaquete = costoPaquete;
	}

	public String getCodigoBarrasPaquete() {
		return codigoBarrasPaquete;
	}

	public void setCodigoBarrasPaquete(String codigoBarrasPaquete) {
		this.codigoBarrasPaquete = codigoBarrasPaquete;
	}

	public int getStockDisponible() {
		return stockDisponible;
	}

	public void setStockDisponible(int stockDisponible) {
		this.stockDisponible = stockDisponible;
	}

	public int getStockPaquetes() {
		return stockPaquetes;
	}

	public void setStockPaquetes(int stockPaquetes) {
		this.stockPaquetes = stockPaquetes;
	}

	public int getStockSueltas() {
		return stockSueltas;
	}

	public void setStockSueltas(int stockSueltas) {
		this.stockSueltas = stockSueltas;
	}

	public int getAlertaBajo() {
		return alertaBajo;
	}

	public int getAlertaMedio() {
		return alertaMedio;
	}

	public void setAlerta(int bajo, int medio) {
		this.alertaBajo = bajo;
		this.alertaMedio = medio;
	}

	public UUID getProveedorId() {
		return proveedorId;
	}

	public void setProveedorId(UUID proveedorId) {
		this.proveedorId = proveedorId;
	}

	public boolean isActivo() {
		return activo;
	}

	public void setActivo(boolean activo) {
		this.activo = activo;
	}

	public BigDecimal getProgramadoPrecio() {
		return programadoPrecio;
	}

	public BigDecimal getProgramadoPrecioPaquete() {
		return programadoPrecioPaquete;
	}

	public Instant getProgramadoFecha() {
		return programadoFecha;
	}

	public String getProgramadoPor() {
		return programadoPor;
	}

	public void programarPrecio(BigDecimal precio, BigDecimal precioPaquete, Instant fecha, String por) {
		this.programadoPrecio = precio;
		this.programadoPrecioPaquete = precioPaquete;
		this.programadoFecha = fecha;
		this.programadoPor = por;
	}

	/** Copia de solo lectura: los lotes se cambian con {@link #agregarLote} y {@link #reemplazarLotes}. */
	public List<Lote> getLotes() {
		return List.copyOf(lotes);
	}

	public void agregarLote(Lote lote) {
		lotes.add(lote);
	}

	public void reemplazarLotes(List<Lote> nuevos) {
		lotes.clear();
		lotes.addAll(nuevos);
	}
}
