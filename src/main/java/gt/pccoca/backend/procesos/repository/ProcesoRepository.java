package gt.pccoca.backend.procesos.repository;

import gt.pccoca.backend.procesos.entity.Proceso;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProcesoRepository extends JpaRepository<Proceso, UUID> {

	List<Proceso> findByEstadoNotOrderByFechaIngresoDesc(String estado);

	List<Proceso> findByTipoAndEstado(String tipo, String estado);

	List<Proceso> findByEstadoOrderByFechaIngresoAsc(String estado);

	List<Proceso> findByTipoAndEstadoNot(String tipo, String estado);

	List<Proceso> findByEntregaFechaGreaterThanEqualAndEntregaFechaLessThan(Instant desde, Instant hasta);

	List<Proceso> findByTipoAndEntregaFechaGreaterThanEqualAndEntregaFechaLessThan(String tipo, Instant desde,
			Instant hasta);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from Proceso p where p.id = :id")
	Optional<Proceso> findConBloqueo(@Param("id") UUID id);
}
