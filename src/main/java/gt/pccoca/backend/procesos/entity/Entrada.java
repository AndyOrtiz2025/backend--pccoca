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
 * Lo que manda el mostrador a Paola (trámite) u Oscar (servicio técnico): reemplaza el WhatsApp.
 * Se convierte en proceso o se descarta; nunca se borra. Los datos que dictó el cliente van
 * cifrados y, con los documentos, se borran 30 días después de entregar o descartar.
 */
@Entity
@Table(name = "entrada")
public class Entrada extends BaseEntity {

	public static final String TRAMITE = "tramite";
	public static final String SERVICIO = "servicio";

	@Column(nullable = false, updatable = false, length = 8)
	private String tipo;

	@Column(nullable = false, updatable = false)
	private Instant fecha;

	@Column(name = "usuario_id", nullable = false, updatable = false)
	private UUID usuarioId;

	@Column(name = "enviada_por", nullable = false, updatable = false, length = 60)
	private String enviadaPor;

	@Column(name = "cliente_nombre", nullable = false, updatable = false, length = 100)
	private String clienteNombre;

	@Column(name = "cliente_telefono", updatable = false, length = 9)
	private String clienteTelefono;

	@Column(length = 500, updatable = false)
	private String notas;

	@Column(nullable = false)
	private boolean leida;

	@Column(name = "convertida_en")
	private UUID convertidaEn;

	@Column(name = "descartada_fecha")
	private Instant descartadaFecha;

	@Column(name = "descartada_por", length = 60)
	private String descartadaPor;

	private Instant archivado;

	@Column(name = "documentos_borrados")
	private Instant documentosBorrados;

	// ─── Trámite ───

	@Column(name = "tramite_id", updatable = false)
	private UUID tramiteId;

	@Column(name = "tramite_nombre", updatable = false, length = 140)
	private String tramiteNombre;

	@Column(name = "pago_estado", updatable = false, length = 10)
	private String pagoEstado;

	@Column(name = "pago_anticipo", updatable = false, precision = 12, scale = 2)
	private BigDecimal pagoAnticipo;

	/** Cifrado. Solo lo ve Paola; nunca el mostrador. */
	@Column(name = "datos_cliente", columnDefinition = "text")
	private String datosCliente;

	@ElementCollection
	@CollectionTable(name = "entrada_documento", joinColumns = @JoinColumn(name = "entrada_id"))
	@OrderColumn(name = "orden")
	private List<Documento> documentos = new ArrayList<>();

	// ─── Servicio ───

	@Column(name = "servicio_id", updatable = false)
	private UUID servicioId;

	@Column(name = "servicio_nombre", updatable = false, length = 100)
	private String servicioNombre;

	@Column(name = "cobro_total", updatable = false, precision = 12, scale = 2)
	private BigDecimal cobroTotal;

	@Column(name = "cobro_detalle", updatable = false, length = 160)
	private String cobroDetalle;

	@Column(updatable = false, length = 12)
	private String equipo;

	@Column(name = "marca_modelo", updatable = false, length = 80)
	private String marcaModelo;

	@Column(updatable = false, length = 500)
	private String falla;

	@ElementCollection
	@CollectionTable(name = "entrada_accesorio", joinColumns = @JoinColumn(name = "entrada_id"))
	@OrderColumn(name = "orden")
	@Column(name = "texto", nullable = false, length = 100)
	private List<String> accesorios = new ArrayList<>();

	protected Entrada() {
	}

	private Entrada(String tipo, Instant fecha, UUID usuarioId, String enviadaPor, String clienteNombre,
			String clienteTelefono, String notas) {
		this.tipo = tipo;
		this.fecha = fecha;
		this.usuarioId = usuarioId;
		this.enviadaPor = enviadaPor;
		this.clienteNombre = clienteNombre;
		this.clienteTelefono = clienteTelefono;
		this.notas = notas;
	}

	/** Datos comunes de quién la manda y para qué cliente. */
	public record Base(Instant fecha, UUID usuarioId, String enviadaPor, String clienteNombre, String clienteTelefono,
			String notas) {
	}

	public static Entrada deTramite(Base b, UUID tramiteId, String tramiteNombre, String pagoEstado,
			BigDecimal pagoAnticipo, String datosClienteCifrados, List<Documento> documentos) {
		Entrada e = new Entrada(TRAMITE, b.fecha(), b.usuarioId(), b.enviadaPor(), b.clienteNombre(),
				b.clienteTelefono(), b.notas());
		e.tramiteId = tramiteId;
		e.tramiteNombre = tramiteNombre;
		e.pagoEstado = pagoEstado;
		e.pagoAnticipo = pagoAnticipo;
		e.datosCliente = datosClienteCifrados;
		e.documentos.addAll(documentos);
		return e;
	}

	/** El servicio elegido del catálogo y su precio fijo (cada dato puede faltar). */
	public record ServicioElegido(UUID id, String nombre, BigDecimal total, String detalle) {
	}

	/** El equipo que deja el cliente. */
	public record Equipo(String tipo, String marcaModelo, String falla, List<String> accesorios) {
	}

	public static Entrada deServicio(Base b, ServicioElegido servicio, Equipo equipo) {
		Entrada e = new Entrada(SERVICIO, b.fecha(), b.usuarioId(), b.enviadaPor(), b.clienteNombre(),
				b.clienteTelefono(), b.notas());
		e.servicioId = servicio.id();
		e.servicioNombre = servicio.nombre();
		e.cobroTotal = servicio.total();
		e.cobroDetalle = servicio.detalle();
		e.equipo = equipo.tipo();
		e.marcaModelo = equipo.marcaModelo();
		e.falla = equipo.falla();
		e.accesorios.addAll(equipo.accesorios());
		return e;
	}

	public boolean pendiente() {
		return convertidaEn == null && descartadaFecha == null;
	}

	public void marcarLeida() {
		this.leida = true;
	}

	public void convertidaEn(UUID procesoId) {
		this.leida = true;
		this.convertidaEn = procesoId;
	}

	public void descartar(Instant fecha, String por) {
		this.leida = true;
		this.descartadaFecha = fecha;
		this.descartadaPor = por;
	}

	public void archivar(Instant fecha) {
		this.archivado = fecha;
	}

	/** Pasaron 30 días desde que se entregó o descartó: se borran los datos personales. */
	public void borrarDocumentos(Instant fecha) {
		this.documentosBorrados = fecha;
		this.datosCliente = null;
	}

	public UUID usuarioId() {
		return usuarioId;
	}

	public String getTipo() {
		return tipo;
	}

	public Instant getFecha() {
		return fecha;
	}

	public String getEnviadaPor() {
		return enviadaPor;
	}

	public String getClienteNombre() {
		return clienteNombre;
	}

	public String getClienteTelefono() {
		return clienteTelefono;
	}

	public String getNotas() {
		return notas;
	}

	public boolean isLeida() {
		return leida;
	}

	public UUID getConvertidaEn() {
		return convertidaEn;
	}

	public Instant getDescartadaFecha() {
		return descartadaFecha;
	}

	public String getDescartadaPor() {
		return descartadaPor;
	}

	public Instant getArchivado() {
		return archivado;
	}

	public Instant getDocumentosBorrados() {
		return documentosBorrados;
	}

	public UUID getTramiteId() {
		return tramiteId;
	}

	public String getTramiteNombre() {
		return tramiteNombre;
	}

	public String getPagoEstado() {
		return pagoEstado;
	}

	public BigDecimal getPagoAnticipo() {
		return pagoAnticipo;
	}

	public String getDatosCliente() {
		return datosCliente;
	}

	public List<Documento> getDocumentos() {
		return documentos;
	}

	public UUID getServicioId() {
		return servicioId;
	}

	public String getServicioNombre() {
		return servicioNombre;
	}

	public BigDecimal getCobroTotal() {
		return cobroTotal;
	}

	public String getCobroDetalle() {
		return cobroDetalle;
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
