package gt.pccoca.backend.procesos.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * Archivo subido: documento de una entrada (DPI, recibo: solo Paola), archivo trabajado para
 * entregar al cliente o papel guardado en la ficha de un cliente frecuente (solo Paola). En disco se guarda con su id, nunca con el nombre que traía.
 */
@Entity
@Table(name = "archivo")
public class Archivo extends BaseEntity {

	public static final String CARPETA_ENTRADAS = "entradas";
	public static final String CARPETA_ENTREGAS = "entregas";
	public static final String CARPETA_CLIENTES = "clientes";

	@Column(nullable = false, updatable = false, length = 120)
	private String nombre;

	@Column(nullable = false, updatable = false, length = 20)
	private String tipo;

	@Column(nullable = false, updatable = false)
	private int tamano;

	@Column(name = "entrada_id", updatable = false)
	private UUID entradaId;

	@Column(name = "proceso_id", updatable = false)
	private UUID procesoId;

	@Column(name = "cliente_id", updatable = false)
	private UUID clienteId;

	@Column(nullable = false, updatable = false)
	private Instant subido;

	@Column(nullable = false, updatable = false, length = 60)
	private String por;

	/** Se borró del disco (30 días después de entregar o descartar). */
	private Instant borrado;

	protected Archivo() {
	}

	private Archivo(String nombre, String tipo, int tamano, Instant subido, String por) {
		this.nombre = nombre;
		this.tipo = tipo;
		this.tamano = tamano;
		this.subido = subido;
		this.por = por;
	}

	public static Archivo deEntrada(UUID entradaId, String nombre, String tipo, int tamano, Instant subido, String por) {
		Archivo a = new Archivo(nombre, tipo, tamano, subido, por);
		a.entradaId = entradaId;
		return a;
	}

	public static Archivo paraEntregar(UUID procesoId, String nombre, String tipo, int tamano, Instant subido,
			String por) {
		Archivo a = new Archivo(nombre, tipo, tamano, subido, por);
		a.procesoId = procesoId;
		return a;
	}

	public static Archivo deCliente(UUID clienteId, String nombre, String tipo, int tamano, Instant subido,
			String por) {
		Archivo a = new Archivo(nombre, tipo, tamano, subido, por);
		a.clienteId = clienteId;
		return a;
	}

	public String carpeta() {
		if (entradaId != null) {
			return CARPETA_ENTRADAS;
		}
		return procesoId != null ? CARPETA_ENTREGAS : CARPETA_CLIENTES;
	}

	public void borrado(Instant fecha) {
		this.borrado = fecha;
	}

	public String getNombre() {
		return nombre;
	}

	public String getTipo() {
		return tipo;
	}

	public int getTamano() {
		return tamano;
	}

	public UUID getEntradaId() {
		return entradaId;
	}

	public UUID getProcesoId() {
		return procesoId;
	}

	public UUID getClienteId() {
		return clienteId;
	}

	public Instant getSubido() {
		return subido;
	}

	public String getPor() {
		return por;
	}

	public Instant getBorrado() {
		return borrado;
	}
}
