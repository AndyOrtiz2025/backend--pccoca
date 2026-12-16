package gt.pccoca.backend.catalogos.repository;

import gt.pccoca.backend.catalogos.entity.Tramite;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TramiteRepository extends JpaRepository<Tramite, UUID> {

	List<Tramite> findByActivoTrue();

	List<Tramite> findByModuloId(UUID moduloId);

	long countByModuloId(UUID moduloId);
}
