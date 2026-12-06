package gt.pccoca.backend.ventas.repository;

import gt.pccoca.backend.ventas.entity.Comprobante;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ComprobanteRepository extends JpaRepository<Comprobante, UUID> {

	Optional<Comprobante> findByNumero(String numero);

	/** Bloqueada: dos devoluciones de la misma boleta a la vez no devuelven de más. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from Comprobante c where c.id = :id")
	Optional<Comprobante> findConBloqueo(@Param("id") UUID id);
}
