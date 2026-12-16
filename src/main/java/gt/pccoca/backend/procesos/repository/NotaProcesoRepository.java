package gt.pccoca.backend.procesos.repository;

import gt.pccoca.backend.procesos.entity.NotaProceso;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotaProcesoRepository extends JpaRepository<NotaProceso, UUID> {

	List<NotaProceso> findByProcesoIdInOrderByFechaAsc(Collection<UUID> procesos);

	void deleteByProcesoId(UUID procesoId);
}
