package gt.pccoca.backend.pendientes.repository;

import gt.pccoca.backend.pendientes.entity.PagoCuenta;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PagoCuentaRepository extends JpaRepository<PagoCuenta, UUID> {

	List<PagoCuenta> findByCuentaIdOrderByFechaDesc(UUID cuentaId);

	List<PagoCuenta> findByCuentaIdIn(Collection<UUID> cuentas);

	List<PagoCuenta> findByFechaGreaterThanEqualAndFechaLessThan(Instant desde, Instant hasta);
}
