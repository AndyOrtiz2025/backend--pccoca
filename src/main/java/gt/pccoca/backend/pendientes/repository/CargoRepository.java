package gt.pccoca.backend.pendientes.repository;

import gt.pccoca.backend.pendientes.entity.Cargo;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CargoRepository extends JpaRepository<Cargo, UUID> {

	List<Cargo> findByCuentaIdOrderByFechaDesc(UUID cuentaId);

	List<Cargo> findByCuentaIdIn(Collection<UUID> cuentas);
}
