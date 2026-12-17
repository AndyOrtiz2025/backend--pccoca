package gt.pccoca.backend.usuarios.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import gt.pccoca.backend.shared.security.Rol;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Cuenta para entrar al sistema. La contraseña solo se guarda como hash BCrypt. */
@Entity
@Table(name = "usuario")
public class Usuario extends BaseEntity {

	/** Con lo que entra: "carlos", "luis.p". Siempre en minúsculas; nunca se reusa. */
	@Column(nullable = false, updatable = false, length = 20)
	private String usuario;

	@Column(nullable = false, length = 60)
	private String nombre;

	@Convert(converter = Rol.ConvertidorBd.class)
	@Column(nullable = false, updatable = false, length = 10)
	private Rol rol;

	/** Solo Paola y Oscar: para recuperar la contraseña. */
	@Column(length = 120)
	private String correo;

	@Column(length = 9)
	private String telefono;

	@Column(name = "contrasena_hash", nullable = false, length = 100)
	private String contrasenaHash;

	@Convert(converter = EstadoUsuario.ConvertidorBd.class)
	@Column(nullable = false, length = 10)
	private EstadoUsuario estado = EstadoUsuario.ACTIVO;

	@Column(name = "intentos_fallidos", nullable = false)
	private int intentosFallidos;

	@Column(name = "bloqueado_hasta")
	private Instant bloqueadoHasta;

	@Column(name = "ultimo_ingreso")
	private Instant ultimoIngreso;

	/** Foto de perfil (solo Paola y Oscar), en la tabla imagen. */
	@Column(name = "foto_id")
	private UUID fotoId;

	protected Usuario() {
	}

	public Usuario(String usuario, String nombre, Rol rol, String contrasenaHash) {
		this.usuario = usuario;
		this.nombre = nombre;
		this.rol = rol;
		this.contrasenaHash = contrasenaHash;
	}

	public boolean estaActivo() {
		return estado == EstadoUsuario.ACTIVO;
	}

	public String getUsuario() {
		return usuario;
	}

	public String getNombre() {
		return nombre;
	}

	public void setNombre(String nombre) {
		this.nombre = nombre;
	}

	public Rol getRol() {
		return rol;
	}

	public String getCorreo() {
		return correo;
	}

	public void setCorreo(String correo) {
		this.correo = correo;
	}

	public String getTelefono() {
		return telefono;
	}

	public void setTelefono(String telefono) {
		this.telefono = telefono;
	}

	public String getContrasenaHash() {
		return contrasenaHash;
	}

	public void setContrasenaHash(String contrasenaHash) {
		this.contrasenaHash = contrasenaHash;
	}

	public EstadoUsuario getEstado() {
		return estado;
	}

	public void setEstado(EstadoUsuario estado) {
		this.estado = estado;
	}

	public int getIntentosFallidos() {
		return intentosFallidos;
	}

	public void setIntentosFallidos(int intentosFallidos) {
		this.intentosFallidos = intentosFallidos;
	}

	public Instant getBloqueadoHasta() {
		return bloqueadoHasta;
	}

	public void setBloqueadoHasta(Instant bloqueadoHasta) {
		this.bloqueadoHasta = bloqueadoHasta;
	}

	public Instant getUltimoIngreso() {
		return ultimoIngreso;
	}

	public void setUltimoIngreso(Instant ultimoIngreso) {
		this.ultimoIngreso = ultimoIngreso;
	}

	public UUID getFotoId() {
		return fotoId;
	}

	public void setFotoId(UUID fotoId) {
		this.fotoId = fotoId;
	}
}
