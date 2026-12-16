package gt.pccoca.backend.pendientes.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Cuenta de fiado de un cliente u organización. Con saldo Q 0.00 se conserva (puede volver); al
 * "eliminarla" se desactiva para no perder el historial de lo fiado.
 */
@Entity
@Table(name = "cuenta")
public class Cuenta extends BaseEntity {

	public static final String ORGANIZACION = "organizacion";
	public static final String INDIVIDUAL = "individual";

	@Column(nullable = false, length = 100)
	private String nombre;

	/** Sin tildes ni mayúsculas: no se permiten dos cuentas con el mismo nombre en un grupo. */
	@Column(name = "nombre_normalizado", nullable = false, length = 100)
	private String nombreNormalizado;

	@Column(nullable = false, length = 12)
	private String grupo;

	@Column(length = 9)
	private String telefono;

	@Column(length = 500)
	private String notas;

	@Column(nullable = false, updatable = false)
	private Instant creada;

	@Column(nullable = false)
	private boolean activa = true;

	protected Cuenta() {
	}

	public Cuenta(Instant creada) {
		this.creada = creada;
	}

	public void datos(String nombre, String nombreNormalizado, String grupo, String telefono, String notas) {
		this.nombre = nombre;
		this.nombreNormalizado = nombreNormalizado;
		this.grupo = grupo;
		this.telefono = telefono;
		this.notas = notas;
	}

	public void desactivar() {
		this.activa = false;
	}

	public boolean esOrganizacion() {
		return ORGANIZACION.equals(grupo);
	}

	public String getNombre() {
		return nombre;
	}

	public String getGrupo() {
		return grupo;
	}

	public String getTelefono() {
		return telefono;
	}

	public String getNotas() {
		return notas;
	}

	public Instant getCreada() {
		return creada;
	}

	public boolean isActiva() {
		return activa;
	}
}
