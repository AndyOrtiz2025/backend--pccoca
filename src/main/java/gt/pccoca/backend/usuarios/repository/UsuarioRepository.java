package gt.pccoca.backend.usuarios.repository;

import gt.pccoca.backend.shared.security.Rol;
import gt.pccoca.backend.usuarios.entity.EstadoUsuario;
import gt.pccoca.backend.usuarios.entity.Usuario;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UsuarioRepository extends JpaRepository<Usuario, UUID> {

	/** Los usuarios se guardan siempre en minúsculas. */
	Optional<Usuario> findByUsuario(String usuario);

	/** Incluye eliminados: su usuario queda reservado. */
	boolean existsByUsuario(String usuario);

	Optional<Usuario> findByCorreoIgnoreCase(String correo);

	List<Usuario> findByRolAndEstadoNot(Rol rol, EstadoUsuario estado);

	/** Incluye eliminados: solo puede haber una cuenta con rol paola y una con rol oscar. */
	boolean existsByRol(Rol rol);
}
