package gt.pccoca.backend.clientes.repository;

import gt.pccoca.backend.clientes.entity.NotaCliente;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotaClienteRepository extends JpaRepository<NotaCliente, UUID> {

	List<NotaCliente> findByClienteIdOrderByFechaDescIdDesc(UUID clienteId);

	Optional<NotaCliente> findByIdAndClienteId(UUID id, UUID clienteId);

	long countByClienteId(UUID clienteId);
}
