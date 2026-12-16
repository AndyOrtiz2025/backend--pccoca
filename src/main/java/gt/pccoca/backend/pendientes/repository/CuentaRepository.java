package gt.pccoca.backend.pendientes.repository;

import gt.pccoca.backend.pendientes.entity.Cuenta;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CuentaRepository extends JpaRepository<Cuenta, UUID> {

	List<Cuenta> findByActivaTrue();

	Optional<Cuenta> findByIdAndActivaTrue(UUID id);

	boolean existsByGrupoAndNombreNormalizadoAndActivaTrue(String grupo, String nombreNormalizado);

	Optional<Cuenta> findFirstByNombreNormalizadoAndActivaTrue(String nombreNormalizado);

	boolean existsByGrupoAndNombreNormalizadoAndActivaTrueAndIdNot(String grupo, String nombreNormalizado, UUID id);

	/** Bloqueada: dos pagos o cargos a la vez sobre la misma cuenta no se pisan. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from Cuenta c where c.id = :id and c.activa = true")
	Optional<Cuenta> findConBloqueo(@Param("id") UUID id);
}
