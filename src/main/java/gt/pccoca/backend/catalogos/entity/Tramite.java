package gt.pccoca.backend.catalogos.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Trámite del catálogo (Paola). Nunca se borra: se desactiva. */
@Entity
@Table(name = "tramite")
public class Tramite extends BaseEntity {

	@Column(name = "modulo_id", nullable = false)
	private UUID moduloId;

	@Column(nullable = false, length = 100)
	private String nombre;

	@ElementCollection
	@CollectionTable(name = "tramite_requisito", joinColumns = @JoinColumn(name = "tramite_id"))
	@OrderColumn(name = "orden")
	@Column(name = "texto", nullable = false, length = 120)
	private List<String> requisitos = new ArrayList<>();

	@Embedded
	private Precio precio;

	/** Al terminarlo se entrega la tarjeta SAT (NIT, contraseña de Agencia Virtual y correo). */
	@Column(name = "tarjeta_sat", nullable = false)
	private boolean tarjetaSat;

	@Column(nullable = false)
	private boolean activo = true;

	public void datos(UUID moduloId, String nombre, List<String> requisitos, Precio precio, boolean tarjetaSat) {
		this.moduloId = moduloId;
		this.nombre = nombre;
		this.requisitos.clear();
		this.requisitos.addAll(requisitos);
		this.precio = precio;
		this.tarjetaSat = tarjetaSat;
	}

	public void setActivo(boolean activo) {
		this.activo = activo;
	}

	public UUID getModuloId() {
		return moduloId;
	}

	public String getNombre() {
		return nombre;
	}

	public List<String> getRequisitos() {
		return requisitos;
	}

	/** Pendiente sin nota se guarda con todo en null: igual devuelve un precio (sin monto). */
	public Precio getPrecio() {
		return precio == null ? Precio.PENDIENTE : precio;
	}

	public boolean isTarjetaSat() {
		return tarjetaSat;
	}

	public boolean isActivo() {
		return activo;
	}
}
