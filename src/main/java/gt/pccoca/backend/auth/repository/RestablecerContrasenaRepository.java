package gt.pccoca.backend.auth.repository;

import gt.pccoca.backend.auth.entity.RestablecerContrasena;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RestablecerContrasenaRepository extends JpaRepository<RestablecerContrasena, UUID> {

	Optional<RestablecerContrasena> findByTokenHash(String tokenHash);

	/** Pedir otro enlace anula los anteriores que no se usaron. */
	@Modifying
	@Query("""
			update RestablecerContrasena r set r.anulado = :ahora
			 where r.usuarioId = :usuarioId and r.usado is null and r.anulado is null
			""")
	int anularAnteriores(@Param("usuarioId") UUID usuarioId, @Param("ahora") Instant ahora);
}
