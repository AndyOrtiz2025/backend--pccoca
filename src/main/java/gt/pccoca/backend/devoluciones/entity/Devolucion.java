package gt.pccoca.backend.devoluciones.entity;

import gt.pccoca.backend.ventas.entity.DocumentoDeMostrador;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Devolución de un cliente. La boleta original no cambia: sus devoluciones se buscan por
 * {@code comprobanteId}. Nunca se modifica.
 */
@Entity
@Table(name = "devolucion")
public class Devolucion extends DocumentoDeMostrador {

	@Column(name = "comprobante_id", updatable = false)
	private UUID comprobanteId;

	@Column(name = "numero_compra", length = 10, updatable = false)
	private String numeroCompra;

	/** Qué devolución de esa boleta es (1 la primera, 2 si ya se había usado…). */
	@Column(updatable = false)
	private Integer vez;

	@Column(name = "fecha_compra", nullable = false, updatable = false)
	private LocalDate fechaCompra;

	@Column(nullable = false, updatable = false)
	private int dias;

	@Column(name = "autorizo_por", length = 10, updatable = false)
	private String autorizoPor;

	@Column(name = "autorizo_motivo", length = 150, updatable = false)
	private String autorizoMotivo;

	@Column(nullable = false, precision = 12, scale = 2, updatable = false)
	private BigDecimal saldo;

	@Column(name = "total_llevo", nullable = false, precision = 12, scale = 2, updatable = false)
	private BigDecimal totalLlevo;

	@Column(nullable = false, precision = 12, scale = 2, updatable = false)
	private BigDecimal diferencia;

	@OneToMany(mappedBy = "devolucion", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("orden")
	private List<LineaDevolucion> lineas = new ArrayList<>();

	protected Devolucion() {
	}

	public Devolucion(String numero, Instant fecha, UUID usuarioId, String usuario, String atendio) {
		super(numero, fecha, usuarioId, usuario, atendio);
	}

	public void deLaBoleta(UUID comprobanteId, String numeroCompra, int vez) {
		this.comprobanteId = comprobanteId;
		this.numeroCompra = numeroCompra;
		this.vez = vez;
	}

	public void cerrar(LocalDate fechaCompra, int dias, String autorizoPor, String autorizoMotivo, BigDecimal saldo,
			BigDecimal totalLlevo, BigDecimal diferencia) {
		this.fechaCompra = fechaCompra;
		this.dias = dias;
		this.autorizoPor = autorizoPor;
		this.autorizoMotivo = autorizoMotivo;
		this.saldo = saldo;
		this.totalLlevo = totalLlevo;
		this.diferencia = diferencia;
	}

	public void agregar(LineaDevolucion linea) {
		linea.asignar(this, lineas.size());
		lineas.add(linea);
	}

	public List<LineaDevolucion> devuelto() {
		return lineas.stream().filter(LineaDevolucion::esDevuelto).toList();
	}

	public List<LineaDevolucion> llevo() {
		return lineas.stream().filter(l -> !l.esDevuelto()).toList();
	}

	public UUID getComprobanteId() {
		return comprobanteId;
	}

	public String getNumeroCompra() {
		return numeroCompra;
	}

	public Integer getVez() {
		return vez;
	}

	public LocalDate getFechaCompra() {
		return fechaCompra;
	}

	public int getDias() {
		return dias;
	}

	public String getAutorizoPor() {
		return autorizoPor;
	}

	public String getAutorizoMotivo() {
		return autorizoMotivo;
	}

	public BigDecimal getSaldo() {
		return saldo;
	}

	public BigDecimal getTotalLlevo() {
		return totalLlevo;
	}

	public BigDecimal getDiferencia() {
		return diferencia;
	}

	public List<LineaDevolucion> getLineas() {
		return lineas;
	}
}
