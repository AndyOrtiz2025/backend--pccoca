package gt.pccoca.backend.productos.repository;

import gt.pccoca.backend.productos.entity.Categoria;
import gt.pccoca.backend.productos.entity.Subcategoria;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubcategoriaRepository extends JpaRepository<Subcategoria, UUID> {

	List<Subcategoria> findByCategoria(Categoria categoria);
}
