package gt.pccoca.backend.compras.repository;

import gt.pccoca.backend.compras.entity.EstadoReclamo;
import gt.pccoca.backend.compras.entity.Reclamo;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReclamoRepository extends JpaRepository<Reclamo, UUID> {

	List<Reclamo> findByAdminAndEstado(String admin, EstadoReclamo estado);

	List<Reclamo> findByAdmin(String admin);

	List<Reclamo> findByAdminAndProveedorId(String admin, UUID proveedorId);

	/** Bloqueado: dos clics a "Resolver" no lo resuelven dos veces. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select r from Reclamo r where r.id = :id")
	Optional<Reclamo> findConBloqueo(@Param("id") UUID id);
}
