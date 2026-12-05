package gt.pccoca.backend.productos.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Foto de un producto: aquí solo el tipo y el tamaño; el archivo está en disco. */
@Entity
@Table(name = "imagen")
public class Imagen extends BaseEntity {

	/** Carpeta en disco (MediaStorageService). */
	public static final String CARPETA = "imagenes";

	@Column(nullable = false, length = 20)
	private String tipo;

	@Column(nullable = false)
	private int tamano;

	protected Imagen() {
	}

	public Imagen(String tipo, int tamano) {
		this.tipo = tipo;
		this.tamano = tamano;
	}

	public String getTipo() {
		return tipo;
	}

	public int getTamano() {
		return tamano;
	}
}
