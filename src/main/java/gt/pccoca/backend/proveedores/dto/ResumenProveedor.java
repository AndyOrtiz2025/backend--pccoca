package gt.pccoca.backend.proveedores.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.productos.entity.Categoria;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Proveedor con lo del mes de quien lo pide (igual a {@code ResumenProveedor} del front). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ResumenProveedor(UUID id, String nombre, String nit, String contacto, String telefono, String correo,
		String direccion, List<Integer> diasVisita, List<Categoria> surte, String notas, boolean activo,
		Instant ultimaCompra, BigDecimal totalMes, int comprasMes, int reclamosPendientes) {

	public static ResumenProveedor de(ProveedorResponse p, Instant ultimaCompra, BigDecimal totalMes, int comprasMes,
			int reclamosPendientes) {
		return new ResumenProveedor(p.id(), p.nombre(), p.nit(), p.contacto(), p.telefono(), p.correo(), p.direccion(),
				p.diasVisita(), p.surte(), p.notas(), p.activo(), ultimaCompra, totalMes, comprasMes, reclamosPendientes);
	}
}
