package gt.pccoca.backend.procesos.repository;

import gt.pccoca.backend.procesos.entity.Archivo;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ArchivoRepository extends JpaRepository<Archivo, UUID> {

	List<Archivo> findByEntradaIdInOrderBySubidoAsc(Collection<UUID> entradas);

	List<Archivo> findByProcesoIdInOrderBySubidoAsc(Collection<UUID> procesos);

	List<Archivo> findByClienteIdOrderBySubidoAsc(UUID clienteId);

	long countByClienteId(UUID clienteId);

	long countByProcesoId(UUID procesoId);
}
