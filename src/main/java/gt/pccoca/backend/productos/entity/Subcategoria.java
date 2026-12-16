package gt.pccoca.backend.productos.entity;

import gt.pccoca.backend.shared.Textos;
import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Subcategoría creada a mano ("Útiles escolares"). Las que usan los productos salen de ellos. */
@Entity
@Table(name = "subcategoria")
public class Subcategoria extends BaseEntity {

	@Convert(converter = Categoria.ConvertidorBd.class)
	@Column(nullable = false, length = 12)
	private Categoria categoria;

	@Column(nullable = false, length = 60)
	private String nombre;

	@Column(name = "nombre_normalizado", nullable = false, length = 60)
	private String nombreNormalizado;

	protected Subcategoria() {
	}

	public Subcategoria(Categoria categoria, String nombre) {
		this.categoria = categoria;
		this.nombre = nombre;
		this.nombreNormalizado = Textos.normalizar(nombre);
	}

	public Categoria getCategoria() {
		return categoria;
	}

	public String getNombre() {
		return nombre;
	}

	public String getNombreNormalizado() {
		return nombreNormalizado;
	}
}
