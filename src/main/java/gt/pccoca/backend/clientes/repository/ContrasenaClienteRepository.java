package gt.pccoca.backend.clientes.repository;

import gt.pccoca.backend.clientes.entity.ContrasenaCliente;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ContrasenaClienteRepository extends JpaRepository<ContrasenaCliente, UUID> {

	List<ContrasenaCliente> findByClienteIdOrderByCreatedAtAscIdAsc(UUID clienteId);

	Optional<ContrasenaCliente> findByIdAndClienteId(UUID id, UUID clienteId);

	long countByClienteId(UUID clienteId);

	@Query("select distinct c.servicio from ContrasenaCliente c")
	List<String> servicios();
}
