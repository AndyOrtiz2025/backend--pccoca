package gt.pccoca.backend.catalogos.entity;

import gt.pccoca.backend.shared.Textos;
import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Servicio técnico de Oscar. Nunca se borra: se desactiva. */
@Entity
@Table(name = "servicio")
public class Servicio extends BaseEntity {

	@Column(nullable = false, length = 100)
	private String nombre;

	@Column(length = 300)
	private String descripcion;

	/** Ícono de la tarjeta (nombre de Lucide, ej. "cctv"). */
	@Column(nullable = false, length = 20)
	private String icono;

	@Embedded
	private Precio precio;

	@Column(nullable = false)
	private boolean activo = true;

	@OneToMany(mappedBy = "servicio", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("orden")
	private List<OpcionServicio> opciones = new ArrayList<>();

	/** Una opción nueva (nombre y precio). */
	public record Opcion(String nombre, BigDecimal precio) {
	}

	public void datos(String nombre, String descripcion, String icono, Precio precio) {
		this.nombre = nombre;
		this.descripcion = descripcion;
		this.icono = icono;
		this.precio = precio;
	}

	/**
	 * Las opciones conservan su id si siguen con el mismo nombre (las entradas que ya las usan no
	 * se pierden); las que ya no están se quitan.
	 */
	public void opciones(List<Opcion> nuevas) {
		List<OpcionServicio> quedan = new ArrayList<>();
		for (int i = 0; i < nuevas.size(); i++) {
			Opcion o = nuevas.get(i);
			String clave = Textos.normalizar(o.nombre());
			Optional<OpcionServicio> existente = opciones.stream()
					.filter(x -> Textos.normalizar(x.getNombre()).equals(clave) && !quedan.contains(x))
					.findFirst();
			OpcionServicio opcion = existente.orElseGet(() -> new OpcionServicio(this, o.nombre(), o.precio()));
			opcion.actualizar(i, o.nombre(), o.precio());
			quedan.add(opcion);
		}
		opciones.retainAll(quedan);
		quedan.stream().filter(o -> !opciones.contains(o)).forEach(opciones::add);
		opciones.sort((a, b) -> Integer.compare(quedan.indexOf(a), quedan.indexOf(b)));
	}

	public void setActivo(boolean activo) {
		this.activo = activo;
	}

	public String getNombre() {
		return nombre;
	}

	public String getDescripcion() {
		return descripcion;
	}

	public String getIcono() {
		return icono;
	}

	/** Pendiente sin nota se guarda con todo en null: igual devuelve un precio (sin monto). */
	public Precio getPrecio() {
		return precio == null ? Precio.PENDIENTE : precio;
	}

	public boolean isActivo() {
		return activo;
	}

	public List<OpcionServicio> getOpciones() {
		return opciones;
	}
}
