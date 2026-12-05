package gt.pccoca.backend.pedidos.repository;

import gt.pccoca.backend.pedidos.entity.Pedido;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PedidoRepository extends JpaRepository<Pedido, UUID> {

	List<Pedido> findByAdminOrderByFechaDesc(String admin);

	List<Pedido> findByAdminAndProveedorIdOrderByFechaAsc(String admin, UUID proveedorId);

	/** Bloqueado: dos revisiones del mismo paquete al mismo tiempo no suman dos veces. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from Pedido p where p.id = :id")
	Optional<Pedido> findConBloqueo(@Param("id") UUID id);

	/** Pedidos de los que se trae lo pendiente, bloqueados en orden (no se traban). */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from Pedido p where p.id in :ids order by p.id")
	List<Pedido> findConBloqueoOrdenados(@Param("ids") Collection<UUID> ids);
}
