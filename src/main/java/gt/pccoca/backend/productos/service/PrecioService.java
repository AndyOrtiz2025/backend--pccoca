package gt.pccoca.backend.productos.service;

import gt.pccoca.backend.inventario.service.StockService;
import gt.pccoca.backend.productos.dto.CambioPrecioResponse;
import gt.pccoca.backend.productos.dto.ProductoResponse;
import gt.pccoca.backend.productos.entity.Presentacion;
import gt.pccoca.backend.productos.entity.Producto;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.money.Dinero;
import gt.pccoca.backend.shared.security.UsuarioActual;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cambiar el precio (Paola u Oscar), por unidad o por caja: de una vez, o programado para
 * cuando se acaben las unidades que costaron distinto. El mayoreo debe quedar más barato.
 */
@Service
public class PrecioService {

	private static final String CODIGO = "PRECIO_INVALIDO";

	private final ProductoService productos;
	private final Clock clock;

	public PrecioService(ProductoService productos, Clock clock) {
		this.productos = productos;
		this.clock = clock;
	}

	@Transactional
	public CambioPrecioResponse cambiar(UsuarioActual yo, UUID id, Presentacion presentacion, BigDecimal precioNuevo,
			boolean alAcabarse) {
		Producto p = productos.administradoConBloqueo(yo, id);
		BigDecimal precio = Dinero.redondear(precioNuevo);
		validar(p, presentacion, precio);
		if (!alAcabarse) {
			aplicar(p, presentacion, precio);
			return new CambioPrecioResponse(ProductoResponse.de(p), false);
		}
		if (presentacion == Presentacion.PAQUETE && !p.seVendeLaCaja()) {
			throw BusinessException.conflict(CODIGO, p.getNombre() + " no se vende por caja");
		}
		// Se suma a lo que ya estaba programado (puede haber precio de unidad y de caja).
		p.programarPrecio(presentacion == Presentacion.UNIDAD ? precio : p.getProgramadoPrecio(),
				presentacion == Presentacion.PAQUETE ? precio : p.getProgramadoPrecioPaquete(), Instant.now(clock),
				yo.nombre());
		StockService.recortarLotes(p);
		boolean aplicado = StockService.aplicarProgramadoSiToca(p);
		return new CambioPrecioResponse(ProductoResponse.de(p), !aplicado);
	}

	/** Quitar el precio programado: se queda el precio de hoy. */
	@Transactional
	public ProductoResponse cancelarProgramado(UsuarioActual yo, UUID id) {
		Producto p = productos.administradoConBloqueo(yo, id);
		p.quitarPrecioProgramado();
		return ProductoResponse.de(p);
	}

	private static void validar(Producto p, Presentacion presentacion, BigDecimal precio) {
		if (presentacion == Presentacion.PAQUETE) {
			if (!p.esFraccionable()) {
				throw BusinessException.conflict(CODIGO, p.getNombre() + " no se vende por caja");
			}
			mayoreoMasBarato(p.getMayoreoPaquetePrecio(), precio);
		} else {
			mayoreoMasBarato(p.getMayoreoPrecio(), precio);
		}
	}

	private static void mayoreoMasBarato(BigDecimal mayoreo, BigDecimal precio) {
		if (mayoreo != null && mayoreo.compareTo(precio) >= 0) {
			throw BusinessException.conflict(CODIGO, "El mayoreo (Q " + mayoreo.setScale(2, RoundingMode.HALF_UP)
					+ ") debe quedar más barato que el precio. Cámbialo desde Editar producto.");
		}
	}

	private static void aplicar(Producto p, Presentacion presentacion, BigDecimal precio) {
		if (presentacion == Presentacion.PAQUETE) {
			p.setPrecioPaquete(precio);
		} else {
			p.setPrecio(precio);
		}
	}
}
