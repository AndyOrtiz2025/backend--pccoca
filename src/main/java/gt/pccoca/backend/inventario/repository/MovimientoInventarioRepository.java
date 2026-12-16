package gt.pccoca.backend.inventario.repository;

import gt.pccoca.backend.inventario.entity.MovimientoInventario;
import gt.pccoca.backend.inventario.entity.TipoMovimiento;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MovimientoInventarioRepository extends JpaRepository<MovimientoInventario, UUID> {

	/** Del más reciente al más antiguo. */
	@Query("select m from MovimientoInventario m where m.productoId = :productoId order by m.fecha desc, m.createdAt desc")
	List<MovimientoInventario> historial(@Param("productoId") UUID productoId);

	@Query("""
			select m from MovimientoInventario m
			 where m.tipo = :tipo and m.fecha >= :desde and m.fecha < :hasta and m.productoId in :productos
			 order by m.fecha desc
			""")
	List<MovimientoInventario> delTipoEntre(@Param("tipo") TipoMovimiento tipo, @Param("desde") Instant desde,
			@Param("hasta") Instant hasta, @Param("productos") Collection<UUID> productos);
}
