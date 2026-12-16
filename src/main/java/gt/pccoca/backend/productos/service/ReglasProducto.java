package gt.pccoca.backend.productos.service;

import gt.pccoca.backend.productos.dto.ProductoParecido;
import gt.pccoca.backend.productos.dto.ProductoRequest;
import gt.pccoca.backend.productos.entity.Categoria;
import gt.pccoca.backend.productos.entity.Producto;
import gt.pccoca.backend.shared.Textos;
import gt.pccoca.backend.shared.exception.FieldValidationException;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Reglas del formulario de producto, iguales a {@code productoSchema} del front, más una regla
 * nueva: el costo es obligatorio (sin costo el producto cuenta como Q 0, el tope del vale de
 * descuento no lo protege y la ganancia de los reportes sale inflada).
 */
public final class ReglasProducto {

	public static final int MAX_CANTIDAD = 100_000;
	public static final int MAX_POR_PAQUETE = 10_000;
	private static final BigDecimal MAX_DINERO = new BigDecimal("100000");

	public static final Pattern CODIGO = Pattern.compile("^(LIB|TEC|VAR)-\\d{4}$");
	public static final Pattern CODIGO_BARRAS = Pattern.compile("^[A-Za-z0-9-]{4,32}$");
	private static final Pattern SOLO_LETRAS = Pattern.compile("^[\\p{L} ]+$");
	private static final String MSG_BARRAS = "Solo letras, números y guion (4 a 32 caracteres)";
	private static final String MSG_SIN_MAYOREO = "Tecnología tiene precios fijos, sin mayoreo";

	private ReglasProducto() {
	}

	/**
	 * Revisa todo el formulario y lanza 400 con cada campo que falla (el front muestra el primero).
	 *
	 * @param alCrear el stock inicial solo se pide al crear
	 */
	public static void validar(ProductoRequest d, boolean alCrear) {
		Map<String, String> f = new LinkedHashMap<>();
		String nombre = Textos.limpiar(d.nombre());
		if (nombre == null || nombre.length() < 2) {
			f.put("nombre", "Escribe el nombre");
		} else if (nombre.length() > 120) {
			f.put("nombre", "Máximo 120 caracteres");
		}
		String codigo = d.codigo() == null ? "" : d.codigo().strip().toUpperCase(Locale.ROOT);
		if (!CODIGO.matcher(codigo).matches()) {
			f.put("codigo", "Formato: LIB-0001, TEC-0001 o VAR-0001");
		}
		String barras = Textos.vacioANull(d.codigoBarras());
		if (barras != null && !CODIGO_BARRAS.matcher(barras).matches()) {
			f.put("codigoBarras", MSG_BARRAS);
		}
		Categoria categoria = categoria(d.categoria());
		if (categoria == null) {
			f.put("categoria", "Elige la categoría");
		}
		if (d.subcategoria() != null && d.subcategoria().strip().length() > 60) {
			f.put("subcategoria", "Máximo 60 caracteres");
		}
		if (d.descripcion() != null && d.descripcion().strip().length() > 500) {
			f.put("descripcion", "Máximo 500 caracteres");
		}
		dinero(f, "precio", "El precio", d.precio(), true);
		if (d.precio() != null && !f.containsKey("precio") && d.precio().signum() <= 0) {
			f.put("precio", "El precio debe ser mayor a 0");
		}
		if (d.fraccionable() == null) {
			if (d.costo() == null) {
				f.put("costo", "Escribe el costo");
			} else {
				dinero(f, "costo", "El costo", d.costo(), true);
			}
		}
		if (d.mayoreo() != null) {
			desdeMayoreo(f, "mayoreo.desde", d.mayoreo().desde(), "El mayoreo aplica desde 2 unidades o más");
			dinero(f, "mayoreo.precio", "El precio de mayoreo", d.mayoreo().precio(), true);
		}
		medida(f, "nombreUnidad", d.nombreUnidad(), "Escribe cómo se llama la unidad");
		validarPaquete(f, d.fraccionable());
		if (alCrear) {
			entero(f, "stockInicial", "El stock inicial", d.stockInicial(), true);
			entero(f, "sueltasIniciales", "Las unidades sueltas", d.sueltasIniciales(), false);
		}
		ProductoRequest.Alerta alerta = alerta(d);
		entero(f, "alerta.bajo", "El stock bajo", alerta.bajo(), true);
		entero(f, "alerta.medio", "El stock medio", alerta.medio(), true);
		if (!f.containsKey("alerta.medio") && alerta.medio() < 1) {
			f.put("alerta.medio", "El stock medio debe ser al menos 1");
		}
		if (d.proveedorId() != null && !d.proveedorId().isBlank() && uuid(d.proveedorId()) == null) {
			f.put("proveedorId", "Ese proveedor no existe");
		}
		if (f.isEmpty()) {
			reglasCruzadas(f, d, codigo, categoria, alerta);
		}
		if (!f.isEmpty()) {
			throw new FieldValidationException(f);
		}
	}

	private static void validarPaquete(Map<String, String> f, ProductoRequest.Fraccionable fr) {
		if (fr == null) {
			return;
		}
		Integer u = fr.unidadesPorPaquete();
		if (u == null || u < 2) {
			f.put("fraccionable.unidadesPorPaquete", "Un paquete debe traer al menos 2 unidades");
		} else if (u > MAX_POR_PAQUETE) {
			f.put("fraccionable.unidadesPorPaquete", "Máximo 10,000 por paquete");
		}
		medida(f, "fraccionable.nombrePaquete", fr.nombrePaquete(), "Escribe cómo se llama el paquete");
		dinero(f, "fraccionable.precioPaquete", "El precio por paquete", fr.precioPaquete(), false);
		if (fr.mayoreoPaquete() != null) {
			desdeMayoreo(f, "fraccionable.mayoreoPaquete.desde", fr.mayoreoPaquete().desde(),
					"El mayoreo aplica desde 2 o más");
			dinero(f, "fraccionable.mayoreoPaquete.precio", "El precio de mayoreo", fr.mayoreoPaquete().precio(), true);
		}
		if (fr.costoPaquete() == null) {
			f.put("fraccionable.costoPaquete", "Escribe el costo por paquete");
		} else {
			dinero(f, "fraccionable.costoPaquete", "El costo por paquete", fr.costoPaquete(), true);
		}
		String barras = Textos.vacioANull(fr.codigoBarrasPaquete());
		if (barras != null && !CODIGO_BARRAS.matcher(barras).matches()) {
			f.put("fraccionable.codigoBarrasPaquete", MSG_BARRAS);
		}
	}

	/** Las reglas que comparan campos entre sí (superRefine del front). */
	private static void reglasCruzadas(Map<String, String> f, ProductoRequest d, String codigo, Categoria categoria,
			ProductoRequest.Alerta alerta) {
		if (alerta.medio() <= alerta.bajo()) {
			f.put("alerta.medio", "El stock medio debe ser mayor que el stock bajo");
		}
		if (!codigo.startsWith(categoria.prefijo())) {
			f.put("codigo", "En esta categoría el código empieza con " + categoria.prefijo() + "-");
		}
		boolean tecnologia = categoria == Categoria.TECNOLOGIA;
		if (d.mayoreo() != null && tecnologia) {
			f.put("mayoreo", MSG_SIN_MAYOREO);
		}
		if (d.mayoreo() != null && d.mayoreo().precio().compareTo(d.precio()) >= 0) {
			f.put("mayoreo.precio", "El precio de mayoreo debe ser menor al precio normal");
		}
		ProductoRequest.Fraccionable fr = d.fraccionable();
		if (fr != null) {
			if (fr.mayoreoPaquete() != null && tecnologia) {
				f.put("fraccionable.mayoreoPaquete", MSG_SIN_MAYOREO);
			}
			if (fr.vende() && (fr.precioPaquete() == null || fr.precioPaquete().signum() <= 0)) {
				f.put("fraccionable.precioPaquete", "El precio por paquete debe ser mayor a 0");
			}
			if (fr.mayoreoPaquete() != null && fr.vende() && fr.precioPaquete() != null
					&& fr.mayoreoPaquete().precio().compareTo(fr.precioPaquete()) >= 0) {
				f.put("fraccionable.mayoreoPaquete.precio", "El mayoreo debe ser menor al precio normal");
			}
			String barrasCaja = Textos.vacioANull(fr.codigoBarrasPaquete());
			String barras = Objects.requireNonNullElse(Textos.vacioANull(d.codigoBarras()), codigo);
			if (barrasCaja != null && (barrasCaja.equalsIgnoreCase(codigo) || barrasCaja.equalsIgnoreCase(barras))) {
				f.put("fraccionable.codigoBarrasPaquete", "El código de la caja debe ser distinto al de la unidad");
			}
		}
		if (Boolean.TRUE.equals(d.aplicaConsumoInterno()) && categoria == Categoria.VARIOS) {
			f.put("aplicaConsumoInterno", "Productos Varios no aplica a consumo interno");
		}
	}

	/** El semáforo que viene, o el sugerido (bajo 7, medio 20) si no viene. */
	public static ProductoRequest.Alerta alerta(ProductoRequest d) {
		return d.alerta() == null || d.alerta().bajo() == null && d.alerta().medio() == null
				? new ProductoRequest.Alerta(7, 20)
				: d.alerta();
	}

	public static Categoria categoria(String valor) {
		try {
			return valor == null ? null : Categoria.desde(valor);
		} catch (IllegalArgumentException ex) {
			return null;
		}
	}

	public static UUID uuid(String valor) {
		try {
			return valor == null || valor.isBlank() ? null : UUID.fromString(valor.strip());
		} catch (IllegalArgumentException ex) {
			return null;
		}
	}

	/** Siguiente código libre de la categoría: si el último es LIB-0070, sugiere LIB-0071. */
	public static String siguienteCodigo(List<String> codigos, Categoria categoria) {
		Pattern patron = Pattern.compile("^" + categoria.prefijo() + "-(\\d{4})$");
		int mayor = codigos.stream()
				.map(patron::matcher)
				.filter(java.util.regex.Matcher::matches)
				.mapToInt(m -> numero(m.group(1)))
				.max()
				.orElse(0);
		return categoria.prefijo() + "-" + String.format("%04d", mayor + 1);
	}

	/**
	 * Productos de la misma categoría con un nombre igual o parecido ("Naylon" ↔ "Nylon adhesivo").
	 * Solo sirve para avisar: hay productos distintos con nombres parecidos (Folder carta / oficio).
	 */
	public static List<ProductoParecido> parecidos(List<Producto> productos, String nombre, Categoria categoria,
			UUID excluir) {
		String nuevo = Textos.normalizar(nombre);
		if (nuevo.length() < 3) {
			return List.of();
		}
		int palabras = nuevo.split(" ").length;
		return productos.stream()
				.filter(p -> p.getCategoria() == categoria && !p.getId().equals(excluir))
				.map(p -> {
					String otro = Textos.normalizar(p.getNombre());
					String[] partes = otro.split(" ");
					String inicio = String.join(" ", java.util.Arrays.copyOf(partes, Math.min(palabras, partes.length)));
					boolean igual = otro.equals(nuevo);
					boolean cerca = igual || parecido(nuevo, otro) || parecido(nuevo, inicio)
							|| (nuevo.length() >= 5 && (otro.contains(nuevo) || nuevo.contains(otro)));
					return cerca ? new ProductoParecido(p.getId(), p.getCodigo(), p.getNombre(), p.isActivo(), igual) : null;
				})
				.filter(Objects::nonNull)
				.sorted(Comparator.comparing(ProductoParecido::igual).reversed())
				.limit(5)
				.toList();
	}

	/** "0070" → 70 (0 si no es un número). */
	private static int numero(String digitos) {
		try {
			return Integer.parseInt(digitos);
		} catch (NumberFormatException ex) {
			return 0;
		}
	}

	private static boolean parecido(String a, String b) {
		int tope = Math.max(1, Math.max(a.length(), b.length()) / 5);
		return Textos.distancia(a, b) <= tope;
	}

	// ─── Campos sueltos ───

	private static void dinero(Map<String, String> f, String campo, String etiqueta, BigDecimal monto,
			boolean obligatorio) {
		if (monto == null) {
			if (obligatorio) {
				f.put(campo, etiqueta + ": escribe un número");
			}
			return;
		}
		if (monto.signum() < 0) {
			f.put(campo, etiqueta + " no puede ser negativo");
		} else if (monto.compareTo(MAX_DINERO) > 0) {
			f.put(campo, etiqueta + " es demasiado alto");
		} else if (monto.stripTrailingZeros().scale() > 2) {
			f.put(campo, etiqueta + ": máximo 2 decimales");
		}
	}

	private static void entero(Map<String, String> f, String campo, String etiqueta, Integer valor,
			boolean obligatorio) {
		if (valor == null) {
			if (obligatorio) {
				f.put(campo, etiqueta + ": escribe un número");
			}
			return;
		}
		if (valor < 0) {
			f.put(campo, etiqueta + " no puede ser negativo");
		} else if (valor > MAX_CANTIDAD) {
			f.put(campo, etiqueta + ": máximo 100,000");
		}
	}

	private static void desdeMayoreo(Map<String, String> f, String campo, Integer desde, String minimo) {
		if (desde == null || desde < 2) {
			f.put(campo, minimo);
		} else if (desde > MAX_POR_PAQUETE) {
			f.put(campo, "Revisa desde cuántas aplica el mayoreo");
		}
	}

	private static void medida(Map<String, String> f, String campo, String valor, String vacio) {
		if (valor == null) {
			return;
		}
		String limpio = valor.strip();
		if (limpio.length() < 2) {
			f.put(campo, vacio);
		} else if (limpio.length() > 20) {
			f.put(campo, "Máximo 20 letras");
		} else if (!SOLO_LETRAS.matcher(limpio).matches()) {
			f.put(campo, "Solo letras");
		}
	}
}
