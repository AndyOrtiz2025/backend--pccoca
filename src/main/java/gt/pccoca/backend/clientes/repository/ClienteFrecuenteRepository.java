package gt.pccoca.backend.clientes.repository;

import gt.pccoca.backend.clientes.entity.ClienteFrecuente;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ClienteFrecuenteRepository extends JpaRepository<ClienteFrecuente, UUID> {

	Optional<ClienteFrecuente> findByNombreNormalizado(String nombreNormalizado);

	/** Cuántas contraseñas tiene cada cliente (para la lista). */
	@Query("select c.clienteId as id, count(c) as total from ContrasenaCliente c group by c.clienteId")
	List<Conteo> contarContrasenas();

	/** Cuántos archivos tiene cada cliente (para la lista). */
	@Query("select a.clienteId as id, count(a) as total from Archivo a where a.clienteId is not null group by a.clienteId")
	List<Conteo> contarArchivos();

	interface Conteo {

		UUID getId();

		Long getTotal();
	}
}
