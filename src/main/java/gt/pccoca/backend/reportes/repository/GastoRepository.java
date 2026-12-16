package gt.pccoca.backend.reportes.repository;

import gt.pccoca.backend.reportes.entity.Gasto;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GastoRepository extends JpaRepository<Gasto, UUID> {

	List<Gasto> findByDuenoAndMesOrderByPosicionAsc(String dueno, String mes);
}
