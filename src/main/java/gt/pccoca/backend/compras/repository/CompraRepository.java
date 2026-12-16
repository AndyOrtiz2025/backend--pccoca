package gt.pccoca.backend.compras.repository;

import gt.pccoca.backend.compras.entity.Compra;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CompraRepository extends JpaRepository<Compra, UUID> {

	/** Las compras de un admin, con sus líneas (para el resumen y el detalle de proveedores). */
	@EntityGraph(attributePaths = "lineas")
	List<Compra> findByAdmin(String admin);

	List<Compra> findByFechaGreaterThanEqualAndFechaLessThan(Instant desde, Instant hasta);

	@EntityGraph(attributePaths = "lineas")
	List<Compra> findByAdminAndProveedorIdOrderByFechaDesc(String admin, UUID proveedorId);
}
