package gt.pccoca.backend.comunicacion.repository;

import gt.pccoca.backend.comunicacion.entity.Recordatorio;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface RecordatorioRepository extends JpaRepository<Recordatorio, UUID> {

	List<Recordatorio> findByDueno(String dueno);

	Optional<Recordatorio> findByIdAndDueno(UUID id, String dueno);

	/** "Vaciar": quita todos los terminados de una persona. */
	@Modifying
	@Query("delete from Recordatorio r where r.dueno = :dueno and r.terminadoFecha is not null")
	int borrarTerminados(String dueno);

	/** Lo terminado hace más de un mes ya no se guarda. */
	@Modifying
	@Query("delete from Recordatorio r where r.terminadoFecha < :antes")
	int borrarTerminadosAntesDe(Instant antes);
}
