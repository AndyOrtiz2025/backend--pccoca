package gt.pccoca.backend.proveedores.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.productos.entity.Categoria;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Proveedor con lo del mes (igual a {@code ResumenProveedor} del front). Las compras y los
 * reclamos llegan en el PR de compras: mientras tanto van en cero.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ResumenProveedor(UUID id, String nombre, String nit, String contacto, String telefono, String correo,
		String direccion, List<Integer> diasVisita, List<Categoria> surte, String notas, boolean activo,
		Instant ultimaCompra, BigDecimal totalMes, int comprasMes, int reclamosPendientes) {

	public static ResumenProveedor sinCompras(ProveedorResponse p) {
		return new ResumenProveedor(p.id(), p.nombre(), p.nit(), p.contacto(), p.telefono(), p.correo(), p.direccion(),
				p.diasVisita(), p.surte(), p.notas(), p.activo(), null, new BigDecimal("0.00"), 0, 0);
	}
}
