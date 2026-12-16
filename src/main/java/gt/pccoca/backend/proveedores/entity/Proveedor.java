package gt.pccoca.backend.proveedores.entity;

import gt.pccoca.backend.productos.entity.Categoria;
import gt.pccoca.backend.shared.Textos;
import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.List;

/** Proveedor de productos. Nunca se borra: se inactiva. */
@Entity
@Table(name = "proveedor")
public class Proveedor extends BaseEntity {

	@Column(nullable = false, length = 80)
	private String nombre;

	/** Para no repetir nombres sin importar mayúsculas, tildes ni espacios. */
	@Column(name = "nombre_normalizado", nullable = false, length = 80)
	private String nombreNormalizado;

	@Column(length = 15)
	private String nit;

	@Column(length = 80)
	private String contacto;

	@Column(length = 9)
	private String telefono;

	@Column(length = 120)
	private String correo;

	@Column(length = 160)
	private String direccion;

	/** Días en que pasa (0 = domingo … 6 = sábado). */
	@Convert(converter = ListasBd.Dias.class)
	@Column(name = "dias_visita", length = 20)
	private List<Integer> diasVisita = List.of();

	@Convert(converter = ListasBd.Categorias.class)
	@Column(nullable = false, length = 40)
	private List<Categoria> surte = List.of();

	@Column(length = 300)
	private String notas;

	@Column(nullable = false)
	private boolean activo = true;

	public String getNombre() {
		return nombre;
	}

	public void setNombre(String nombre) {
		this.nombre = nombre;
		this.nombreNormalizado = Textos.normalizar(nombre);
	}

	public String getNit() {
		return nit;
	}

	public void setNit(String nit) {
		this.nit = nit;
	}

	public String getContacto() {
		return contacto;
	}

	public void setContacto(String contacto) {
		this.contacto = contacto;
	}

	public String getTelefono() {
		return telefono;
	}

	public void setTelefono(String telefono) {
		this.telefono = telefono;
	}

	public String getCorreo() {
		return correo;
	}

	public void setCorreo(String correo) {
		this.correo = correo;
	}

	public String getDireccion() {
		return direccion;
	}

	public void setDireccion(String direccion) {
		this.direccion = direccion;
	}

	public List<Integer> getDiasVisita() {
		return diasVisita;
	}

	public void setDiasVisita(List<Integer> diasVisita) {
		this.diasVisita = diasVisita == null ? List.of() : diasVisita;
	}

	public List<Categoria> getSurte() {
		return surte;
	}

	public void setSurte(List<Categoria> surte) {
		this.surte = surte;
	}

	public String getNotas() {
		return notas;
	}

	public void setNotas(String notas) {
		this.notas = notas;
	}

	public boolean isActivo() {
		return activo;
	}

	public void setActivo(boolean activo) {
		this.activo = activo;
	}
}
