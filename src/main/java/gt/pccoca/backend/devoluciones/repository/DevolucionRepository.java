package gt.pccoca.backend.devoluciones.repository;

import gt.pccoca.backend.devoluciones.entity.Devolucion;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DevolucionRepository extends JpaRepository<Devolucion, UUID> {

	/** Las que ya se hicieron con una boleta, de la más vieja a la más nueva. */
	@EntityGraph(attributePaths = "lineas")
	List<Devolucion> findByComprobanteIdOrderByFechaAsc(UUID comprobanteId);

	@EntityGraph(attributePaths = "lineas")
	List<Devolucion> findAllByOrderByFechaDesc();

	List<Devolucion> findByFechaGreaterThanEqualOrderByFechaDesc(Instant desde);
}
