package gt.pccoca.backend.catalogos.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Cada vez que cambia un precio del catálogo: quién, cuándo, de cuánto a cuánto. */
@Entity
@Table(name = "cambio_precio")
public class CambioPrecio extends BaseEntity {

	@Column(name = "tramite_id", updatable = false)
	private UUID tramiteId;

	@Column(name = "servicio_id", updatable = false)
	private UUID servicioId;

	@Column(nullable = false, updatable = false)
	private Instant fecha;

	@Column(nullable = false, updatable = false, length = 60)
	private String por;

	@Embedded
	@AttributeOverrides({
		@AttributeOverride(name = "monto", column = @Column(name = "antes_precio", updatable = false)),
		@AttributeOverride(name = "montoMax", column = @Column(name = "antes_precio_max", updatable = false)),
		@AttributeOverride(name = "nota", column = @Column(name = "antes_nota", updatable = false)) })
	private Precio antes;

	@Embedded
	@AttributeOverrides({
		@AttributeOverride(name = "monto", column = @Column(name = "ahora_precio", updatable = false)),
		@AttributeOverride(name = "montoMax", column = @Column(name = "ahora_precio_max", updatable = false)),
		@AttributeOverride(name = "nota", column = @Column(name = "ahora_nota", updatable = false)) })
	private Precio ahora;

	protected CambioPrecio() {
	}

	public static CambioPrecio deTramite(UUID tramiteId, Instant fecha, String por, Precio antes, Precio ahora) {
		CambioPrecio c = new CambioPrecio(fecha, por, antes, ahora);
		c.tramiteId = tramiteId;
		return c;
	}

	public static CambioPrecio deServicio(UUID servicioId, Instant fecha, String por, Precio antes, Precio ahora) {
		CambioPrecio c = new CambioPrecio(fecha, por, antes, ahora);
		c.servicioId = servicioId;
		return c;
	}

	private CambioPrecio(Instant fecha, String por, Precio antes, Precio ahora) {
		this.fecha = fecha;
		this.por = por;
		// Copias: un embebido no se comparte entre entidades.
		this.antes = new Precio(antes.getMonto(), antes.getMontoMax(), antes.getNota());
		this.ahora = new Precio(ahora.getMonto(), ahora.getMontoMax(), ahora.getNota());
	}

	public UUID getTramiteId() {
		return tramiteId;
	}

	public UUID getServicioId() {
		return servicioId;
	}

	public Instant getFecha() {
		return fecha;
	}

	public String getPor() {
		return por;
	}

	public Precio getAntes() {
		return antes;
	}

	public Precio getAhora() {
		return ahora;
	}
}
