package gt.pccoca.backend.comunicacion.repository;

import gt.pccoca.backend.comunicacion.entity.NotaPersonal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotaPersonalRepository extends JpaRepository<NotaPersonal, UUID> {

	List<NotaPersonal> findByDuenoOrderByEditadaDesc(String dueno);

	Optional<NotaPersonal> findByIdAndDueno(UUID id, String dueno);

	long countByDueno(String dueno);
}
