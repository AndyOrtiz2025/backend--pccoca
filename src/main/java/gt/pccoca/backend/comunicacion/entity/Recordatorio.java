package gt.pccoca.backend.comunicacion.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Recordatorio de Paola u Oscar. {@code inicio} es la primera vez en hora de Guatemala; las
 * siguientes se cuentan desde ahí. {@code vez} = cuántas veces ya se marcó "Hecho".
 */
@Entity
@Table(name = "recordatorio")
public class Recordatorio extends BaseEntity {

	public static final String UNA_VEZ = "una_vez";

	@Column(nullable = false, updatable = false, length = 6)
	private String dueno;

	@Column(nullable = false, length = 100)
	private String titulo;

	@Column(length = 500)
	private String nota;

	@Column(name = "cliente_id")
	private UUID clienteId;

	@Column(nullable = false)
	private LocalDateTime inicio;

	@Column(name = "repetir_unidad", nullable = false, length = 8)
	private String repetirUnidad;

	@Column(name = "repetir_cada", nullable = false)
	private int repetirCada;

	@Column(name = "insistir_horas", nullable = false)
	private int insistirHoras;

	@Column(nullable = false)
	private int vez;

	@Column(name = "pospuesto_hasta")
	private Instant pospuestoHasta;

	@Column(name = "terminado_fecha")
	private Instant terminadoFecha;

	@Column(name = "terminado_motivo", length = 10)
	private String terminadoMotivo;

	@Column(name = "ultimo_hecho")
	private Instant ultimoHecho;

	@Column(nullable = false)
	private Instant actualizado;

	protected Recordatorio() {
	}

	public Recordatorio(String dueno, Datos d, Instant ahora) {
		this.dueno = dueno;
		this.titulo = d.titulo();
		this.nota = d.nota();
		this.clienteId = d.clienteId();
		this.inicio = d.inicio();
		this.repetirUnidad = d.unidad();
		this.repetirCada = d.cada();
		this.insistirHoras = d.insistirHoras();
		this.actualizado = ahora;
	}

	/** Lo que se elige en el formulario. */
	public record Datos(String titulo, String nota, UUID clienteId, LocalDateTime inicio, String unidad, int cada,
			int insistirHoras) {
	}

	/** Editar empieza de nuevo desde la fecha elegida (se quita lo pospuesto). */
	public void editar(Datos d, Instant ahora) {
		this.titulo = d.titulo();
		this.nota = d.nota();
		this.clienteId = d.clienteId();
		this.inicio = d.inicio();
		this.repetirUnidad = d.unidad();
		this.repetirCada = d.cada();
		this.insistirHoras = d.insistirHoras();
		this.vez = 0;
		this.pospuestoHasta = null;
		this.actualizado = ahora;
	}

	/** "Hecho": si se repite pasa a la vez {@code siguiente}; si era de una vez, se termina. */
	public void hecho(int siguiente, Instant ahora) {
		this.pospuestoHasta = null;
		this.ultimoHecho = ahora;
		this.actualizado = ahora;
		if (UNA_VEZ.equals(repetirUnidad)) {
			terminar("hecho", ahora);
		} else {
			this.vez = siguiente;
		}
	}

	public void posponer(Instant hasta, Instant ahora) {
		this.pospuestoHasta = hasta;
		this.actualizado = ahora;
	}

	public void terminar(String motivo, Instant ahora) {
		this.terminadoFecha = ahora;
		this.terminadoMotivo = motivo;
		this.actualizado = ahora;
	}

	public boolean terminado() {
		return terminadoFecha != null;
	}

	public String getDueno() {
		return dueno;
	}

	public String getTitulo() {
		return titulo;
	}

	public String getNota() {
		return nota;
	}

	public UUID getClienteId() {
		return clienteId;
	}

	public LocalDateTime getInicio() {
		return inicio;
	}

	public String getRepetirUnidad() {
		return repetirUnidad;
	}

	public int getRepetirCada() {
		return repetirCada;
	}

	public int getInsistirHoras() {
		return insistirHoras;
	}

	public int getVez() {
		return vez;
	}

	public Instant getPospuestoHasta() {
		return pospuestoHasta;
	}

	public Instant getTerminadoFecha() {
		return terminadoFecha;
	}

	public String getTerminadoMotivo() {
		return terminadoMotivo;
	}

	public Instant getUltimoHecho() {
		return ultimoHecho;
	}

	public Instant getActualizado() {
		return actualizado;
	}
}
