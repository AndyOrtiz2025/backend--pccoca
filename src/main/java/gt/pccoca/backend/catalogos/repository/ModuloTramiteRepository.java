package gt.pccoca.backend.catalogos.repository;

import gt.pccoca.backend.catalogos.entity.ModuloTramite;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ModuloTramiteRepository extends JpaRepository<ModuloTramite, UUID> {

	List<ModuloTramite> findAllByOrderByOrdenAsc();
}
