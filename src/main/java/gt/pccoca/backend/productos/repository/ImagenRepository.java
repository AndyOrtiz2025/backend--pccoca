package gt.pccoca.backend.productos.repository;

import gt.pccoca.backend.productos.entity.Imagen;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ImagenRepository extends JpaRepository<Imagen, UUID> {
}
