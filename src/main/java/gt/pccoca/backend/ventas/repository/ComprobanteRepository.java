package gt.pccoca.backend.ventas.repository;

import gt.pccoca.backend.ventas.entity.Comprobante;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ComprobanteRepository extends JpaRepository<Comprobante, UUID> {

	Optional<Comprobante> findByNumero(String numero);
}
