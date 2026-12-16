package gt.pccoca.backend.inventario.service;

import gt.pccoca.backend.inventario.dto.EventoHistorial;
import gt.pccoca.backend.inventario.dto.Inventario;
import gt.pccoca.backend.inventario.entity.MovimientoInventario;
import gt.pccoca.backend.inventario.entity.TipoMovimiento;
import gt.pccoca.backend.inventario.repository.MovimientoInventarioRepository;
import gt.pccoca.backend.productos.entity.Categoria;
import gt.pccoca.backend.productos.entity.NivelStock;
import gt.pccoca.backend.productos.entity.Presentacion;
import gt.pccoca.backend.productos.entity.Producto;
import gt.pccoca.backend.productos.repository.ProductoRepository;
import gt.pccoca.backend.productos.service.ProductoService;
import gt.pccoca.backend.shared.Textos;
import gt.pccoca.backend.shared.money.Dinero;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Inventario (cuánto hay, cuánto vale, qué se perdió este mes) e historial de cada producto. */
@Service
public class InventarioService {

	private final ProductoRepository productos;
	private final ProductoService productoService;
	private final MovimientoInventarioRepository movimientos;
	private final HoraGuatemala hora;

	public InventarioService(ProductoRepository productos, ProductoService productoService,
			MovimientoInventarioRepository movimientos, HoraGuatemala hora) {
		this.productos = productos;
		this.productoService = productoService;
		this.movimientos = movimientos;
		this.hora = hora;
	}

	/** Historial del producto (kardex), del más reciente al más antiguo. Solo quien lo administra. */
	@Transactional(readOnly = true)
	public List<EventoHistorial> historial(UsuarioActual yo, UUID productoId) {
		Producto p = productoService.administrado(yo, productoId);
		return movimientos.historial(p.getId()).stream().map(EventoHistorial::de).toList();
	}

	/** Inventario de Paola (Librería y Varios) u Oscar (Tecnología): solo productos activos. */
	@Transactional(readOnly = true)
	public Inventario inventario(UsuarioActual yo) {
		List<Categoria> categorias = Categoria.de(yo.rol());
		List<Producto> todos = productos.findByCategoriaIn(categorias);
		List<Inventario.Fila> filas = ProductoService.ordenados(todos.stream().filter(Producto::isActivo).toList())
				.stream()
				.map(InventarioService::fila)
				.toList();

		var mes = HoraGuatemala.rangoDelMes(hora.mesActual());
		Map<UUID, Producto> porId = todos.stream().collect(Collectors.toMap(Producto::getId, Function.identity()));
		List<Inventario.Merma> mermas = porId.isEmpty() ? List.of()
				: movimientos.delTipoEntre(TipoMovimiento.MERMA, mes.desde(), mes.hasta(), porId.keySet()).stream()
						.map(m -> merma(m, porId.get(m.getProductoId())))
						.toList();

		return new Inventario(yo.rol().valor(), filas,
				suma(filas.stream().map(Inventario.Fila::valorCosto).toList()),
				suma(filas.stream().map(Inventario.Fila::valorPrecio).toList()),
				filas.stream().mapToInt(Inventario.Fila::unidades).sum(),
				Map.of("ok", (int) filas.stream().filter(f -> f.nivel() == NivelStock.OK).count(),
						"bajo", (int) filas.stream().filter(f -> f.nivel() == NivelStock.CRITICO && f.unidades() > 0).count(),
						"agotado", (int) filas.stream().filter(f -> f.unidades() <= 0).count()),
				(int) filas.stream().filter(f -> f.costo() == null && f.unidades() > 0).count(),
				new Inventario.Mermas(mermas, suma(mermas.stream().map(Inventario.Merma::valor).toList())));
	}

	private static Inventario.Fila fila(Producto p) {
		int unidades = p.unidadesTotales();
		BigDecimal costo = p.getCosto() == null ? BigDecimal.ZERO : p.getCosto();
		return new Inventario.Fila(p.getId(), p.getCodigo(), p.getNombre(), p.getCategoria(), unidades, detalle(p),
				p.nivel(), p.getCosto(), p.getPrecio(), Dinero.multiplicar(costo, unidades),
				Dinero.multiplicar(p.getPrecio(), unidades));
	}

	/** "3 cajas + 5 sueltas" en los que vienen en caja; null en los simples. */
	static String detalle(Producto p) {
		if (!p.esFraccionable()) {
			return null;
		}
		String paquete = p.nombreDelPaquete().toLowerCase(Locale.ROOT);
		int cajas = p.getStockPaquetes();
		return cajas + " " + (cajas == 1 ? paquete : Textos.plural(paquete).toLowerCase(Locale.ROOT)) + " + "
				+ sueltas(p, p.getStockSueltas());
	}

	/** "18 unidades", "9 sueltas · 19 cajas" o "120 metros a la venta · 3 rollos en bodega". */
	public static String describirStock(Producto p) {
		String unidad = p.getNombreUnidad() == null || p.getNombreUnidad().isBlank() ? "Unidad" : p.getNombreUnidad().trim();
		if (!p.esFraccionable()) {
			return Textos.cantidadCon(unidad, p.getStockDisponible());
		}
		String cajas = Textos.cantidadCon(p.nombreDelPaquete(), p.getStockPaquetes());
		if (!p.seVendeLaCaja()) {
			return Textos.cantidadCon(unidad, p.getStockSueltas()) + " a la venta · " + cajas + " en bodega";
		}
		return sueltas(p, p.getStockSueltas()) + " · " + cajas;
	}

	/** "5 sueltas" o "120 metros sueltos". */
	static String sueltas(Producto p, int cantidad) {
		String unidad = p.getNombreUnidad();
		if (unidad == null || unidad.equalsIgnoreCase("unidad")) {
			return cantidad + " " + Textos.concordar("suelt", "unidad", cantidad != 1);
		}
		return Textos.cantidadCon(unidad, cantidad) + " " + Textos.concordar("suelt", unidad, cantidad != 1);
	}

	/** Las mermas se valoran a precio de venta (lo que se dejó de vender). */
	private static Inventario.Merma merma(MovimientoInventario m, Producto p) {
		BigDecimal precio = m.getPresentacion() == Presentacion.PAQUETE
				? (p.getPrecioPaquete() == null ? BigDecimal.ZERO : p.getPrecioPaquete())
				: p.getPrecio();
		return new Inventario.Merma(m.getFecha(), p.getNombre(), m.getCantidad(), m.getDetalle(), m.getRegistradoPor(),
				Dinero.multiplicar(precio, m.getCantidad()));
	}

	private static BigDecimal suma(List<BigDecimal> montos) {
		return Dinero.redondear(montos.stream().reduce(BigDecimal.ZERO, BigDecimal::add));
	}
}
