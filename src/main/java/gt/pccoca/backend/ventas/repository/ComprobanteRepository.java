package gt.pccoca.backend.ventas.repository;

import gt.pccoca.backend.ventas.entity.Comprobante;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ComprobanteRepository extends JpaRepository<Comprobante, UUID> {

	Optional<Comprobante> findByNumero(String numero);

	/** Ventas de un rango de fechas con sus líneas (dashboards). */
	/** Lo vendido de cada producto desde siempre: producto, presentación, cantidad y lo cobrado. */
	@Query("""
			select l.productoId, l.presentacion, sum(l.cantidad), sum(l.subtotal - coalesce(l.descuento, 0))
			from LineaComprobante l group by l.productoId, l.presentacion
			""")
	List<Object[]> vendidoPorProducto();

	@Query("select distinct c from Comprobante c left join fetch c.lineas where c.fecha >= :desde and c.fecha < :hasta")
	List<Comprobante> entre(@Param("desde") Instant desde, @Param("hasta") Instant hasta);

	/** Bloqueada: dos devoluciones de la misma boleta a la vez no devuelven de más. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from Comprobante c where c.id = :id")
	Optional<Comprobante> findConBloqueo(@Param("id") UUID id);
}
