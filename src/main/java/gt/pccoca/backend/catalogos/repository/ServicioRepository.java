package gt.pccoca.backend.catalogos.repository;

import gt.pccoca.backend.catalogos.entity.Servicio;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ServicioRepository extends JpaRepository<Servicio, UUID> {

	List<Servicio> findByActivoTrue();
}
