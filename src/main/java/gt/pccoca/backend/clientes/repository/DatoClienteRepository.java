package gt.pccoca.backend.clientes.repository;

import gt.pccoca.backend.clientes.entity.DatoCliente;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DatoClienteRepository extends JpaRepository<DatoCliente, UUID> {

	List<DatoCliente> findByClienteIdOrderByCreatedAtAscIdAsc(UUID clienteId);

	Optional<DatoCliente> findByIdAndClienteId(UUID id, UUID clienteId);

	long countByClienteId(UUID clienteId);

	List<DatoCliente> findAllByOrderByCreatedAtAscIdAsc();
}
