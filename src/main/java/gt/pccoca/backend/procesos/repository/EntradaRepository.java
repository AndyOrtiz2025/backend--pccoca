package gt.pccoca.backend.procesos.repository;

import gt.pccoca.backend.procesos.entity.Entrada;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EntradaRepository extends JpaRepository<Entrada, UUID> {

	List<Entrada> findByTipoOrderByFechaDesc(String tipo);

	List<Entrada> findByTipoAndDescartadaFechaIsNullAndFechaGreaterThanEqual(String tipo, Instant desde);

	List<Entrada> findByTipoAndDescartadaFechaIsNullAndFechaGreaterThanEqualAndFechaLessThan(String tipo,
			Instant desde, Instant hasta);

	long countByTipoAndLeidaFalseAndDescartadaFechaIsNull(String tipo);

	long countByTipoAndFechaGreaterThanEqualAndFechaLessThan(String tipo, Instant desde,
			Instant hasta);

	/** Bloqueada: dos clics a "Pasar a En proceso" no crean dos expedientes. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select e from Entrada e where e.id = :id")
	Optional<Entrada> findConBloqueo(@Param("id") UUID id);

	/** Con documentos todavía guardados (para el borrado de los 30 días). */
	List<Entrada> findByTipoAndDocumentosBorradosIsNull(String tipo);
}
