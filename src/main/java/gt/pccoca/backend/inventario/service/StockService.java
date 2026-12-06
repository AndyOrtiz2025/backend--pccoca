package gt.pccoca.backend.inventario.service;

import gt.pccoca.backend.inventario.entity.MovimientoInventario;
import gt.pccoca.backend.inventario.entity.TipoMovimiento;
import gt.pccoca.backend.inventario.repository.MovimientoInventarioRepository;
import gt.pccoca.backend.productos.dto.ProductoResponse;
import gt.pccoca.backend.productos.dto.ProductoVenta;
import gt.pccoca.backend.productos.entity.Lote;
import gt.pccoca.backend.productos.entity.Presentacion;
import gt.pccoca.backend.productos.entity.Producto;
import gt.pccoca.backend.productos.repository.ProductoRepository;
import gt.pccoca.backend.productos.service.ProductoService;
import gt.pccoca.backend.shared.Textos;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.security.Rol;
import gt.pccoca.backend.shared.security.UsuarioActual;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Todo lo que mueve stock pasa por aquí, siempre con la fila del producto bloqueada
 * (SELECT … FOR UPDATE) hasta que termina la transacción. Así dos personas al mismo tiempo nunca
 * venden, abren o mermean dos veces lo mismo; además la base tiene CHECK (stock >= 0).
 *
 * <p>Cada movimiento queda en el historial (kardex) con cómo quedó el stock.
 */
@Service
public class StockService {

	public static final String CODIGO_STOCK = "STOCK_INSUFICIENTE";
	public static final int MAX_CAJAS_A_LA_VEZ = 1000;

	private final ProductoRepository productos;
	private final ProductoService productoService;
	private final MovimientoInventarioRepository movimientos;
	private final Clock clock;

	public StockService(ProductoRepository productos, ProductoService productoService,
			MovimientoInventarioRepository movimientos, Clock clock) {
		this.productos = productos;
		this.productoService = productoService;
		this.movimientos = movimientos;
		this.clock = clock;
	}

	/**
	 * Abrir cajas: resta {@code cantidad} paquetes cerrados y suma sus unidades a las sueltas. No
	 * es venta ni gasto, solo un cambio de formato. Lo puede hacer cualquier rol (Paola y Oscar,
	 * solo en lo suyo). Al empleado el aviso no le dice cuántas cajas hay.
	 */
	@Transactional
	public ProductoVenta abrirCajas(UsuarioActual yo, UUID id, int cantidad) {
		if (cantidad < 1 || cantidad > MAX_CAJAS_A_LA_VEZ) {
			throw BusinessException.badRequest("CANTIDAD_INVALIDA", "Revisa la cantidad: de 1 a 1,000 a la vez");
		}
		Producto p = yo.rol() == Rol.EMPLEADO
				? productos.findConBloqueo(id).filter(Producto::isActivo).orElseThrow(ProductoService::noExiste)
				: productoService.administradoConBloqueo(yo, id);
		if (!p.esFraccionable()) {
			throw BusinessException.conflict("SIN_PAQUETE", "Este producto no se vende por paquete");
		}
		if (cantidad > p.getStockPaquetes()) {
			throw sinCajas(yo, p);
		}
		p.setStockPaquetes(p.getStockPaquetes() - cantidad);
		p.setStockSueltas(p.getStockSueltas() + cantidad * p.getUnidadesPorPaquete());
		registrar(p, TipoMovimiento.ABRIR_PAQUETE, null, Presentacion.PAQUETE, cantidad,
				cantidad * p.getUnidadesPorPaquete(), -cantidad, null, yo);
		return ProductoVenta.de(p);
	}

	/** Merma desde el producto (Paola u Oscar): dañado, vencido, humedad… Descuenta stock. */
	@Transactional
	public ProductoResponse merma(UsuarioActual yo, UUID id, Presentacion presentacion, int cantidad, String motivo) {
		Producto p = productoService.administradoConBloqueo(yo, id);
		if (presentacion == Presentacion.PAQUETE && !p.esFraccionable()) {
			throw BusinessException.conflict("SIN_PAQUETE", "Este producto no se maneja por paquete");
		}
		sacar(p, presentacion, cantidad, TipoMovimiento.MERMA, motivo, yo);
		return ProductoResponse.de(p);
	}

	/**
	 * Saca stock (merma, venta, fiado, consumo interno, cambio): descuenta de su presentación, lo
	 * toma primero de los lotes viejos para saber su costo real y lo anota en el historial. El
	 * producto ya debe venir bloqueado. Devuelve el costo por unidad o por caja de lo que salió.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public BigDecimal sacar(Producto p, Presentacion presentacion, int cantidad, TipoMovimiento tipo, String detalle,
			UsuarioActual yo) {
		descontar(p, presentacion, cantidad);
		BigDecimal costoUnidad = consumirLotes(p, p.enUnidades(presentacion, cantidad));
		BigDecimal costo = costoUnidad == null || presentacion == Presentacion.UNIDAD ? costoUnidad
				: costoUnidad.multiply(BigDecimal.valueOf(p.getUnidadesPorPaquete())).setScale(2, RoundingMode.HALF_UP);
		boolean paquete = presentacion == Presentacion.PAQUETE;
		registrar(p, tipo, detalle, presentacion, cantidad, paquete ? 0 : -cantidad, paquete ? -cantidad : 0, costo, yo);
		return costo;
	}

	/**
	 * Mete stock (compra, reposición del proveedor): suma a su presentación y lo anota en el
	 * historial. El producto ya debe venir bloqueado. Los lotes y el costo los maneja la compra.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void meter(Producto p, Presentacion presentacion, int cantidad, TipoMovimiento tipo, String detalle,
			BigDecimal costo, UsuarioActual yo) {
		if (cantidad <= 0) {
			return;
		}
		sumar(p, presentacion, cantidad);
		boolean paquete = presentacion == Presentacion.PAQUETE;
		registrar(p, tipo, detalle, presentacion, cantidad, paquete ? 0 : cantidad, paquete ? cantidad : 0, costo, yo);
	}

	/** Suma lo que llegó bueno, en su presentación. */
	static void sumar(Producto p, Presentacion presentacion, int cantidad) {
		if (!p.esFraccionable()) {
			if (presentacion == Presentacion.PAQUETE) {
				throw BusinessException.conflict("SIN_PAQUETE", p.getNombre() + " no se maneja por caja");
			}
			p.setStockDisponible(p.getStockDisponible() + cantidad);
		} else if (presentacion == Presentacion.PAQUETE) {
			p.setStockPaquetes(p.getStockPaquetes() + cantidad);
		} else {
			p.setStockSueltas(p.getStockSueltas() + cantidad);
		}
	}

	/**
	 * Entra una compra con costo por unidad {@code costoNuevo}: lo que ya había al costo anterior
	 * pasa a ser un lote viejo (si el costo cambió), para venderse primero. Se llama ANTES de
	 * sumar lo comprado al stock.
	 */
	public static void guardarLoteAnterior(Producto p, BigDecimal costoNuevo) {
		recortarLotes(p);
		if (p.getCosto() == null || p.getCosto().compareTo(costoNuevo) == 0) {
			return;
		}
		int alCostoActual = p.unidadesTotales() - p.unidadesAnteriores();
		if (alCostoActual > 0) {
			p.getLotes().add(new Lote(alCostoActual, p.getCosto()));
		}
	}

	/**
	 * Cada presentación descuenta de su propio contador; nunca abre cajas sola. Mismos mensajes
	 * que el front (lib/reglas/inventario.ts).
	 */
	static void descontar(Producto p, Presentacion presentacion, int cantidad) {
		if (cantidad <= 0) {
			throw BusinessException.badRequest("CANTIDAD_INVALIDA", "La cantidad debe ser un entero mayor a 0");
		}
		if (!p.esFraccionable()) {
			if (presentacion == Presentacion.PAQUETE) {
				throw BusinessException.conflict("SIN_PAQUETE", "Este producto no se vende por paquete");
			}
			if (cantidad > p.getStockDisponible()) {
				throw BusinessException.conflict(CODIGO_STOCK, "No hay suficiente stock");
			}
			p.setStockDisponible(p.getStockDisponible() - cantidad);
		} else if (presentacion == Presentacion.PAQUETE) {
			if (cantidad > p.getStockPaquetes()) {
				throw BusinessException.conflict(CODIGO_STOCK, "No hay suficientes paquetes cerrados");
			}
			p.setStockPaquetes(p.getStockPaquetes() - cantidad);
		} else {
			if (cantidad > p.getStockSueltas()) {
				throw BusinessException.conflict(CODIGO_STOCK,
						"No alcanzan las unidades sueltas. Abre un nuevo paquete desde el producto.");
			}
			p.setStockSueltas(p.getStockSueltas() - cantidad);
		}
	}

	/**
	 * Lo primero que entra es lo primero que sale: las unidades salen primero de los lotes de
	 * compras anteriores. Devuelve el costo por unidad de lo que salió (promedio si mezcla lotes).
	 * Si con eso se acabaron las anteriores y había precio programado, entra el precio nuevo.
	 */
	static BigDecimal consumirLotes(Producto p, int unidades) {
		int deLotes = Math.min(unidades, p.unidadesAnteriores());
		BigDecimal costoLotes = quitarDeLotes(p.getLotes(), deLotes);
		int resto = unidades - deLotes;
		BigDecimal costo = p.getCosto();
		if (deLotes > 0) {
			// Sin costo actual, lo que no sale de lotes viejos se cuenta al mismo costo que ellos.
			costo = p.getCosto() == null ? costoLotes.divide(BigDecimal.valueOf(deLotes), 2, RoundingMode.HALF_UP)
					: costoLotes.add(p.getCosto().multiply(BigDecimal.valueOf(resto)))
							.divide(BigDecimal.valueOf(unidades), 2, RoundingMode.HALF_UP);
		}
		aplicarProgramadoSiToca(p);
		return costo;
	}

	/** Si los lotes suman más que el stock (algo salió sin pasar por aquí), se recortan los más viejos. */
	public static void recortarLotes(Producto p) {
		int sobran = p.unidadesAnteriores() - p.unidadesTotales();
		if (sobran > 0) {
			quitarDeLotes(p.getLotes(), sobran);
		}
	}

	/** El precio programado entra cuando ya no quedan unidades de compras anteriores. */
	public static boolean aplicarProgramadoSiToca(Producto p) {
		if (!p.tienePrecioProgramado() || p.unidadesAnteriores() > 0) {
			return false;
		}
		BigDecimal unidad = p.getProgramadoPrecio();
		BigDecimal caja = p.esFraccionable() ? p.getProgramadoPrecioPaquete() : null;
		if (unidad != null) {
			p.setPrecio(unidad);
		}
		if (caja != null) {
			p.setPrecioPaquete(caja);
		}
		p.registrarPrecioAplicado(unidad, caja, Instant.now());
		p.quitarPrecioProgramado();
		return true;
	}

	/** Quita unidades de los lotes (los más viejos primero). Devuelve lo que costaron. */
	private static BigDecimal quitarDeLotes(List<Lote> lotes, int unidades) {
		int falta = unidades;
		BigDecimal costo = BigDecimal.ZERO;
		List<Lote> quedan = new ArrayList<>();
		for (Lote l : lotes) {
			int toma = Math.min(l.getUnidades(), falta);
			costo = costo.add(l.getCosto().multiply(BigDecimal.valueOf(toma)));
			falta -= toma;
			if (l.getUnidades() - toma > 0) {
				quedan.add(new Lote(l.getUnidades() - toma, l.getCosto()));
			}
		}
		lotes.clear();
		lotes.addAll(quedan);
		return costo;
	}

	private void registrar(Producto p, TipoMovimiento tipo, String detalle, Presentacion presentacion, int cantidad,
			int cambioUnidades, int cambioPaquetes, BigDecimal costo, UsuarioActual yo) {
		int unidades = p.esFraccionable() ? p.getStockSueltas() : p.getStockDisponible();
		int paquetes = p.esFraccionable() ? p.getStockPaquetes() : 0;
		movimientos.save(new MovimientoInventario(p.getId(), Instant.now(clock), tipo, detalle, presentacion, cantidad,
				cambioUnidades, cambioPaquetes, unidades, paquetes, costo, yo.id(), yo.nombre()));
	}

	/** "Solo quedan 3 cerrados para abrir"; al empleado, sin números. */
	private static BusinessException sinCajas(UsuarioActual yo, Producto p) {
		String nombre = p.nombreDelPaquete();
		if (yo.rol() == Rol.EMPLEADO) {
			return BusinessException.conflict(CODIGO_STOCK, "No hay " + Textos.concordar("tant", nombre, true) + " "
					+ Textos.plural(nombre).toLowerCase(Locale.ROOT) + " " + Textos.concordar("cerrad", nombre, true)
					+ ", prueba con menos");
		}
		int quedan = p.getStockPaquetes();
		String mensaje = quedan == 0 ? "No quedan paquetes cerrados para abrir"
				: quedan == 1 ? "Solo queda 1 cerrado para abrir" : "Solo quedan " + quedan + " cerrados para abrir";
		return BusinessException.conflict(CODIGO_STOCK, mensaje);
	}
}
