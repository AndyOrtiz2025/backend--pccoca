package gt.pccoca.backend.comunicacion.repository;

import gt.pccoca.backend.comunicacion.entity.Comentario;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ComentarioRepository extends JpaRepository<Comentario, UUID> {

	List<Comentario> findByParaOrderByFechaDesc(String para);

	List<Comentario> findByDeUsuarioIdOrderByFechaDesc(UUID deUsuarioId, Limit limite);

	Optional<Comentario> findByIdAndPara(UUID id, String para);

	List<Comentario> findByDeUsuarioIdAndEntendidoGreaterThanEqual(UUID deUsuarioId, Instant desde);

	List<Comentario> findByParaAndFechaGreaterThanEqual(String para, Instant desde);

	long countByParaAndEntendidoIsNull(String para);

	long countByParaAndVistoIsNull(String para);

	@Modifying
	@Query("update Comentario c set c.visto = :ahora where c.para = :para and c.visto is null")
	int marcarVistos(String para, Instant ahora);
}
