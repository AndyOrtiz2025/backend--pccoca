package gt.pccoca.backend.productos.repository;

import gt.pccoca.backend.productos.entity.Categoria;
import gt.pccoca.backend.productos.entity.Producto;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductoRepository extends JpaRepository<Producto, UUID> {

	List<Producto> findByCategoria(Categoria categoria);

	List<Producto> findByCategoriaIn(Collection<Categoria> categorias);

	List<Producto> findByActivoTrue();

	List<Producto> findByActivoTrueAndCategoria(Categoria categoria);

	List<Producto> findByProveedorId(UUID proveedorId);

	long countByProveedorId(UUID proveedorId);

	/**
	 * Bloquea la fila hasta que termine la transacción (SELECT … FOR UPDATE): dos operaciones
	 * sobre el mismo producto esperan su turno y nunca venden ni abren dos veces lo mismo.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from Producto p where p.id = :id")
	Optional<Producto> findConBloqueo(@Param("id") UUID id);

	/**
	 * Varios productos bloqueados SIEMPRE en el mismo orden (por id): así dos ventas con los
	 * mismos productos en distinto orden no se quedan esperando una a la otra.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from Producto p where p.id in :ids order by p.id")
	List<Producto> findConBloqueoOrdenados(@Param("ids") Collection<UUID> ids);

	/** Productos (menos {@code excluir}) que ya usan alguno de esos códigos, internos o de barras. */
	@Query("""
			select p from Producto p
			 where p.id <> :excluir
			   and (upper(p.codigo) in :codigos or upper(p.codigoBarras) in :codigos
			        or upper(p.codigoBarrasPaquete) in :codigos)
			""")
	List<Producto> findConCodigos(@Param("codigos") Collection<String> codigos, @Param("excluir") UUID excluir);

	@Query("select p.codigo from Producto p where p.categoria = :categoria")
	List<String> codigosDe(@Param("categoria") Categoria categoria);
}
