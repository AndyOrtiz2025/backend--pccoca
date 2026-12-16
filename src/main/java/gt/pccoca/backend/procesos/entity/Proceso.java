package gt.pccoca.backend.procesos.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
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

/**
 * Trámite (Paola) o servicio técnico (Oscar) en trabajo: Recibido → En proceso → Listo para
 * entregar → Entregado. Al entregarse sale de las listas, pero se conserva para los reportes.
 */
@Entity
@Table(name = "proceso")
public class Proceso extends BaseEntity {

	public static final String RECIBIDO = "recibido";
	public static final String LISTO = "listo";
	public static final String ENTREGADO = "entregado";
	public static final String ORIGEN_MOSTRADOR = "mostrador";
	public static final String ORIGEN_PAOLA = "paola";

	@Column(nullable = false, updatable = false, length = 8)
	private String tipo;

	/** "paola" (trámites) u "oscar" (servicios). */
	@Column(nullable = false, updatable = false, length = 6)
	private String responsable;

	@Column(name = "entrada_id", updatable = false)
	private UUID entradaId;

	@Column(name = "cliente_nombre", nullable = false, updatable = false, length = 100)
	private String clienteNombre;

	@Column(name = "cliente_telefono", updatable = false, length = 9)
	private String clienteTelefono;

	@Column(name = "fecha_ingreso", nullable = false, updatable = false)
	private Instant fechaIngreso;

	@Column(nullable = false, length = 12)
	private String estado = RECIBIDO;

	@Column(name = "listo_desde")
	private Instant listoDesde;

	@Column(name = "cobro_total", precision = 12, scale = 2)
	private BigDecimal cobroTotal;

	@Column(name = "cobro_anticipo", precision = 12, scale = 2)
	private BigDecimal cobroAnticipo;

	@Column(name = "cobro_detalle", length = 160)
	private String cobroDetalle;

	/** Lo que se acordó en mostrador (cancelado, pendiente o anticipo). */
	@Column(name = "pago_estado", updatable = false, length = 10)
	private String pagoEstado;

	@Column(name = "pago_anticipo", updatable = false, precision = 12, scale = 2)
	private BigDecimal pagoAnticipo;

	@Column(name = "entrega_fecha")
	private Instant entregaFecha;

	@Column(name = "entregado_por", length = 60)
	private String entregadoPor;

	private Instant archivado;

	/** "mostrador" (vino de una entrada) o "paola" (lo registró ella: lo hizo por su cuenta). */
	@Column(nullable = false, updatable = false, length = 10)
	private String origen = ORIGEN_MOSTRADOR;

	/** Lo que el cliente pagó por transferencia: no está en la caja (el cuadre lo descuenta). */
	@Column(nullable = false, updatable = false, precision = 12, scale = 2)
	private BigDecimal transferido = BigDecimal.ZERO;

	/** Lo que quedó debiendo al entregarlo: se cargó a su cuenta de Pendientes. */
	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal fiado = BigDecimal.ZERO;

	// ─── Trámite ───

	@Column(name = "tramite_id", updatable = false)
	private UUID tramiteId;

	@Column(name = "tramite_nombre", updatable = false, length = 140)
	private String tramiteNombre;

	/** Cifrada (NIT, contraseñas de Agencia Virtual y del correo). */
	@Column(name = "tarjeta_sat", columnDefinition = "text")
	private String tarjetaSat;

	@Column(name = "tarjeta_fecha")
	private Instant tarjetaFecha;

	@Column(name = "tarjeta_por", length = 60)
	private String tarjetaPor;

	// ─── Servicio ───

	@Column(updatable = false, length = 12)
	private String equipo;

	@Column(name = "marca_modelo", updatable = false, length = 80)
	private String marcaModelo;

	@Column(updatable = false, length = 500)
	private String falla;

	@ElementCollection
	@CollectionTable(name = "proceso_accesorio", joinColumns = @JoinColumn(name = "proceso_id"))
	@OrderColumn(name = "orden")
	@Column(name = "texto", nullable = false, length = 100)
	private List<String> accesorios = new ArrayList<>();

	protected Proceso() {
	}

	/** Expediente creado desde una entrada (trae su cliente, fecha y lo acordado en mostrador). */
	public Proceso(Entrada e) {
		this.tipo = e.getTipo();
		this.responsable = Entrada.TRAMITE.equals(e.getTipo()) ? "paola" : "oscar";
		this.entradaId = e.getId();
		this.clienteNombre = e.getClienteNombre();
		this.clienteTelefono = e.getClienteTelefono();
		this.fechaIngreso = e.getFecha();
		this.pagoEstado = e.getPagoEstado();
		this.pagoAnticipo = e.getPagoAnticipo();
		this.tramiteId = e.getTramiteId();
		this.tramiteNombre = e.getTramiteNombre();
		this.equipo = e.getEquipo();
		this.marcaModelo = e.getMarcaModelo();
		this.falla = e.getFalla();
		this.accesorios.addAll(e.getAccesorios());
	}

	/**
	 * Trámite que Paola hizo por su cuenta. Queda Listo para que el mostrador lo entregue y cobre
	 * lo que falta, o ya entregado si el cliente le pagó a ella.
	 */
	public static Proceso dePaola(String cliente, String telefono, UUID tramiteId, String tramiteNombre,
			Instant fecha, String pagoEstado, BigDecimal pagoAnticipo, BigDecimal transferido) {
		Proceso p = new Proceso();
		p.tipo = Entrada.TRAMITE;
		p.responsable = ORIGEN_PAOLA;
		p.origen = ORIGEN_PAOLA;
		p.clienteNombre = cliente;
		p.clienteTelefono = telefono;
		p.fechaIngreso = fecha;
		p.tramiteId = tramiteId;
		p.tramiteNombre = tramiteNombre;
		p.pagoEstado = pagoEstado;
		p.pagoAnticipo = pagoAnticipo;
		p.transferido = transferido;
		return p;
	}

	public boolean esDePaola() {
		return ORIGEN_PAOLA.equals(origen);
	}

	public boolean esTramite() {
		return Entrada.TRAMITE.equals(tipo);
	}

	public boolean yaEntregado() {
		return ENTREGADO.equals(estado);
	}

	public void cambiarEstado(String nuevo, Instant ahora) {
		this.estado = nuevo;
		this.listoDesde = LISTO.equals(nuevo) ? ahora : null;
	}

	public void cobro(BigDecimal total, BigDecimal anticipo, String detalle) {
		this.cobroTotal = total;
		this.cobroAnticipo = anticipo;
		this.cobroDetalle = detalle;
	}

	public void entregar(Instant fecha, String por) {
		this.estado = ENTREGADO;
		this.listoDesde = null;
		this.entregaFecha = fecha;
		this.entregadoPor = por;
	}

	/** Lo que falta se carga a Pendientes: la caja solo cuenta lo que entró al entregar. */
	public void fiar(BigDecimal monto) {
		this.fiado = monto;
	}

	/** Lo cobrado al entregarlo (sin lo que quedó en Pendientes). */
	public BigDecimal cobradoAlEntregar() {
		return cobroTotal == null ? null : cobroTotal.subtract(fiado);
	}

	public BigDecimal getFiado() {
		return fiado;
	}

	public void tarjeta(String cifrada, Instant fecha, String por) {
		this.tarjetaSat = cifrada;
		this.tarjetaFecha = fecha;
		this.tarjetaPor = por;
	}

	public void archivar(Instant fecha) {
		this.archivado = fecha;
	}

	public String getOrigen() {
		return origen;
	}

	public BigDecimal getTransferido() {
		return transferido;
	}

	public String getTipo() {
		return tipo;
	}

	public String getResponsable() {
		return responsable;
	}

	public UUID getEntradaId() {
		return entradaId;
	}

	public String getClienteNombre() {
		return clienteNombre;
	}

	public String getClienteTelefono() {
		return clienteTelefono;
	}

	public Instant getFechaIngreso() {
		return fechaIngreso;
	}

	public String getEstado() {
		return estado;
	}

	public Instant getListoDesde() {
		return listoDesde;
	}

	public BigDecimal getCobroTotal() {
		return cobroTotal;
	}

	public BigDecimal getCobroAnticipo() {
		return cobroAnticipo;
	}

	public String getCobroDetalle() {
		return cobroDetalle;
	}

	public String getPagoEstado() {
		return pagoEstado;
	}

	public BigDecimal getPagoAnticipo() {
		return pagoAnticipo;
	}

	public Instant getEntregaFecha() {
		return entregaFecha;
	}

	public String getEntregadoPor() {
		return entregadoPor;
	}

	public Instant getArchivado() {
		return archivado;
	}

	public UUID getTramiteId() {
		return tramiteId;
	}

	public String getTramiteNombre() {
		return tramiteNombre;
	}

	public String getTarjetaSat() {
		return tarjetaSat;
	}

	public Instant getTarjetaFecha() {
		return tarjetaFecha;
	}

	public String getTarjetaPor() {
		return tarjetaPor;
	}

	public String getEquipo() {
		return equipo;
	}

	public String getMarcaModelo() {
		return marcaModelo;
	}

	public String getFalla() {
		return falla;
	}

	public List<String> getAccesorios() {
		return accesorios;
	}
}
