package gt.pccoca.backend.ventas.service;

import gt.pccoca.backend.productos.entity.Categoria;
import gt.pccoca.backend.productos.entity.Presentacion;
import gt.pccoca.backend.productos.entity.Producto;
import gt.pccoca.backend.shared.money.Dinero;
import gt.pccoca.backend.ventas.entity.LineaConProducto;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reglas del carrito y del vale, iguales a las del front (lib/reglas/carrito.ts, precios.ts y
 * descuento.ts) para que los mensajes y los montos coincidan.
 */
public final class ReglasVenta {

	/** Lo que ve el empleado cuando el vale deja la venta en pérdida. No dice costos ni ganancias. */
	public static final String DESCUENTO_NO_FACTIBLE =
			"Este descuento no es factible para la empresa. Consulta con Paola u Oscar.";

	private ReglasVenta() {
	}

	/** Precio que se cobra y si fue de mayoreo. */
	public record Precio(BigDecimal unitario, BigDecimal normal, boolean mayoreo) {
	}

	/** Consumo interno: solo si el producto lo permite y nunca en Productos Varios. */
	static boolean permiteConsumo(Producto p) {
		return p.isAplicaConsumoInterno() && p.getCategoria() != Categoria.VARIOS;
	}

	/** Por paquete solo si tiene paquete y la caja se vende (si solo se guarda en bodega, no). */
	public static boolean permitePaquete(Producto p) {
		return p.esFraccionable() && p.seVendeLaCaja();
	}

	/** Valida la línea contra las reglas del producto. Devuelve el mensaje de error o null. */
	static String validarLinea(Producto p, TipoLinea tipo, Presentacion presentacion, String motivo) {
		if (tipo == TipoLinea.CONSUMO_INTERNO && !permiteConsumo(p)) {
			return "Este producto no aplica a consumo interno";
		}
		if (presentacion == Presentacion.PAQUETE && !permitePaquete(p)) {
			return "Este producto no se vende por paquete";
		}
		if (tipo == TipoLinea.MERMA && (motivo == null || motivo.isBlank())) {
			return "El motivo de la merma es obligatorio";
		}
		return null;
	}

	/**
	 * Precio según presentación y cantidad. El mayoreo solo existe en Librería y Productos Varios,
	 * desde la cantidad configurada y si de verdad es más barato.
	 */
	public static Precio calcularPrecio(Producto p, Presentacion presentacion, int cantidad) {
		boolean admite = p.getCategoria() != Categoria.TECNOLOGIA;
		BigDecimal normal;
		Integer desde;
		BigDecimal precioMayoreo;
		if (presentacion == Presentacion.PAQUETE) {
			normal = p.getPrecioPaquete() == null ? Dinero.CERO : p.getPrecioPaquete();
			desde = p.getMayoreoPaqueteDesde();
			precioMayoreo = p.getMayoreoPaquetePrecio();
		} else {
			normal = p.getPrecio();
			desde = p.getMayoreoDesde();
			precioMayoreo = p.getMayoreoPrecio();
		}
		if (admite && desde != null && precioMayoreo != null && cantidad >= desde
				&& precioMayoreo.compareTo(normal) < 0) {
			return new Precio(precioMayoreo, normal, true);
		}
		return new Precio(normal, normal, false);
	}

	/** Último costo de compra de esa presentación; sin costo configurado cuenta como 0. */
	static BigDecimal costoActual(Producto p, Presentacion presentacion) {
		BigDecimal costo = presentacion == Presentacion.PAQUETE ? p.getCostoPaquete() : p.getCosto();
		return costo == null ? BigDecimal.ZERO : costo;
	}

	/** Copia del producto de hoy para la línea de un documento (comprobante, cambio). */
	public static LineaConProducto.Copia copia(Producto p, Presentacion presentacion, int cantidad, BigDecimal precio,
			BigDecimal subtotal) {
		return new LineaConProducto.Copia(p.getId(), p.getCodigo(), p.getNombre(), presentacion,
				nombrePaquete(p, presentacion), nombreUnidad(p, presentacion), cantidad, precio, subtotal);
	}

	/** "Caja" o "Paquete" para el comprobante. */
	public static String nombrePaquete(Producto p, Presentacion presentacion) {
		return presentacion == Presentacion.PAQUETE ? p.nombreDelPaquete() : null;
	}

	/** "Metro", "Yarda"… solo si se vendió suelto y la unidad tiene nombre propio. */
	public static String nombreUnidad(Producto p, Presentacion presentacion) {
		String nombre = p.getNombreUnidad() == null ? "" : p.getNombreUnidad().trim();
		boolean propio = !nombre.isEmpty() && !nombre.toLowerCase(Locale.ROOT).equals("unidad");
		return presentacion == Presentacion.UNIDAD && propio ? nombre : null;
	}

	/**
	 * ¿Se puede dar este vale? Tiene que haber algo que se cobre, el vale no puede ser mayor o
	 * igual al total y lo cobrado no puede quedar por debajo de lo que costó.
	 */
	static String validarVale(BigDecimal subtotal, BigDecimal costo, BigDecimal monto) {
		if (subtotal.signum() <= 0) {
			return "El vale solo se aplica a productos que se cobran";
		}
		if (monto == null || monto.signum() <= 0) {
			return "Escribe el monto del descuento";
		}
		if (monto.stripTrailingZeros().scale() > Dinero.DECIMALES) {
			return "El monto solo puede tener centavos (2 decimales)";
		}
		if (monto.compareTo(subtotal) >= 0) {
			return "El descuento no puede ser igual o mayor al total";
		}
		if (subtotal.subtract(monto).compareTo(Dinero.redondear(costo)) < 0) {
			return DESCUENTO_NO_FACTIBLE;
		}
		return null;
	}

	/**
	 * Reparte el vale entre las líneas según lo que vale cada una, al centavo (hacia abajo). Lo que
	 * sobra va a la línea más grande, así la suma siempre da el vale exacto.
	 */
	static List<BigDecimal> repartirVale(List<BigDecimal> subtotales, BigDecimal monto) {
		BigDecimal total = subtotales.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
		List<BigDecimal> partes = new ArrayList<>();
		if (total.signum() <= 0 || monto.signum() <= 0) {
			subtotales.forEach(s -> partes.add(Dinero.CERO));
			return partes;
		}
		BigDecimal suma = BigDecimal.ZERO;
		int mayor = 0;
		for (int i = 0; i < subtotales.size(); i++) {
			BigDecimal parte = monto.multiply(subtotales.get(i)).divide(total, Dinero.DECIMALES, RoundingMode.DOWN);
			partes.add(parte);
			suma = suma.add(parte);
			if (subtotales.get(i).compareTo(subtotales.get(mayor)) > 0) {
				mayor = i;
			}
		}
		partes.set(mayor, partes.get(mayor).add(monto.subtract(suma)));
		return partes.stream().map(Dinero::redondear).toList();
	}
}
