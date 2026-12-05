package gt.pccoca.backend.compras.service;

import gt.pccoca.backend.compras.dto.ReclamoResponse;
import gt.pccoca.backend.compras.dto.ResolverReclamoRequest;
import gt.pccoca.backend.compras.entity.EstadoReclamo;
import gt.pccoca.backend.compras.entity.Reclamo;
import gt.pccoca.backend.compras.repository.ReclamoRepository;
import gt.pccoca.backend.inventario.entity.TipoMovimiento;
import gt.pccoca.backend.inventario.service.StockService;
import gt.pccoca.backend.productos.entity.Producto;
import gt.pccoca.backend.productos.repository.ProductoRepository;
import gt.pccoca.backend.proveedores.repository.ProveedorRepository;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.money.Dinero;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Resolver un reclamo: nos repusieron (entra al stock), nos devolvieron el dinero (hasta lo que
 * costó) o se perdió (no entra; cuenta como pérdida en los reportes). Cada admin, los suyos.
 */
@Service
public class ReclamoService {

	private final ReclamoRepository reclamos;
	private final ProductoRepository productos;
	private final ProveedorRepository proveedores;
	private final StockService stock;
	private final HoraGuatemala hora;

	public ReclamoService(ReclamoRepository reclamos, ProductoRepository productos, ProveedorRepository proveedores,
			StockService stock, HoraGuatemala hora) {
		this.reclamos = reclamos;
		this.productos = productos;
		this.proveedores = proveedores;
		this.stock = stock;
		this.hora = hora;
	}

	@Transactional
	public ReclamoResponse resolver(UsuarioActual yo, UUID id, ResolverReclamoRequest datos) {
		EstadoReclamo estado = datos == null ? null : EstadoReclamo.desde(datos.estado())
				.filter(e -> e != EstadoReclamo.PENDIENTE)
				.orElse(null);
		if (estado == null) {
			throw Revisar.invalido("Elige cómo se resolvió");
		}
		BigDecimal monto = datos.monto() == null ? null : Revisar.costo(datos.monto());
		String nota = Revisar.opcional(datos.nota(), 200);

		Reclamo reclamo = reclamos.findConBloqueo(id)
				.filter(r -> r.getAdmin().equals(yo.rol().valor()))
				.orElseThrow(() -> BusinessException.notFound("Ese reclamo ya no existe"));
		if (reclamo.getEstado() != EstadoReclamo.PENDIENTE) {
			throw BusinessException.conflict("RECLAMO_RESUELTO", "Ese reclamo ya se resolvió");
		}
		BigDecimal maximo = Dinero.multiplicar(reclamo.getCostoUnitario(), reclamo.getCantidad());
		if (estado == EstadoReclamo.REEMBOLSADO && monto != null && monto.compareTo(maximo) > 0) {
			throw Revisar.invalido("El reembolso no puede ser mayor a lo que costó (Q " + maximo.toPlainString() + ")");
		}
		if (estado == EstadoReclamo.REPUESTO) {
			Producto p = productos.findConBloqueo(reclamo.getProductoId())
					.orElseThrow(() -> BusinessException.conflict("PRODUCTO_NO_DISPONIBLE", "El producto ya no existe"));
			String proveedor = proveedores.findById(reclamo.getProveedorId()).map(x -> x.getNombre()).orElse(null);
			stock.meter(p, reclamo.getPresentacion(), reclamo.getCantidad(), TipoMovimiento.REPOSICION, proveedor,
					reclamo.getCostoUnitario(), yo);
		}
		reclamo.resolver(estado, hora.ahora(), yo.nombre(),
				estado == EstadoReclamo.REEMBOLSADO ? (monto == null ? maximo : monto) : null, nota);
		return ReclamoResponse.de(reclamo);
	}
}
