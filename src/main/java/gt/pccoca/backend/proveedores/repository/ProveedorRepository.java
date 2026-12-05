package gt.pccoca.backend.proveedores.repository;

import gt.pccoca.backend.proveedores.entity.Proveedor;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProveedorRepository extends JpaRepository<Proveedor, UUID> {

	Optional<Proveedor> findByNombreNormalizado(String nombreNormalizado);

	List<Proveedor> findByActivoTrue();
}
