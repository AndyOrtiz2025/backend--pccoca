package gt.pccoca.backend.catalogos.repository;

import gt.pccoca.backend.catalogos.entity.CambioPrecio;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CambioPrecioRepository extends JpaRepository<CambioPrecio, java.util.UUID> {

	List<CambioPrecio> findByTramiteIdNotNullOrderByFechaDesc();

	List<CambioPrecio> findByServicioIdNotNullOrderByFechaDesc();
}
