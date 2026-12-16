package gt.pccoca.backend.auth.repository;

import gt.pccoca.backend.auth.entity.Sesion;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SesionRepository extends JpaRepository<Sesion, UUID> {

	/** Renueva la actividad solo si la última fue antes de {@code limite} (escribe como mucho una vez por minuto). */
	@Modifying
	@Query("""
			update Sesion s set s.ultimaActividad = :ahora
			 where s.id = :id and s.revocada is null and s.ultimaActividad < :limite
			""")
	int renovar(@Param("id") UUID id, @Param("ahora") Instant ahora, @Param("limite") Instant limite);

	@Modifying
	@Query("update Sesion s set s.revocada = :ahora where s.usuarioId = :usuarioId and s.revocada is null")
	int revocarTodas(@Param("usuarioId") UUID usuarioId, @Param("ahora") Instant ahora);

	@Modifying
	@Query("""
			update Sesion s set s.revocada = :ahora
			 where s.usuarioId = :usuarioId and s.id <> :actual and s.revocada is null
			""")
	int revocarOtras(@Param("usuarioId") UUID usuarioId, @Param("actual") UUID actual, @Param("ahora") Instant ahora);
}
