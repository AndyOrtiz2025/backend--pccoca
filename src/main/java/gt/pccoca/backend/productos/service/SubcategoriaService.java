package gt.pccoca.backend.productos.service;

import gt.pccoca.backend.productos.dto.SubcategoriaRequest;
import gt.pccoca.backend.productos.dto.SubcategoriaResponse;
import gt.pccoca.backend.productos.entity.Categoria;
import gt.pccoca.backend.productos.entity.Producto;
import gt.pccoca.backend.productos.entity.Subcategoria;
import gt.pccoca.backend.productos.repository.ProductoRepository;
import gt.pccoca.backend.productos.repository.SubcategoriaRepository;
import gt.pccoca.backend.shared.Textos;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.exception.FieldValidationException;
import gt.pccoca.backend.shared.security.UsuarioActual;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Subcategorías (Útiles escolares, Escritura, Folders…). "Útiles  escolares" y "utiles escolares"
 * son la misma. Son las creadas a mano más las que ya usan los productos.
 */
@Service
public class SubcategoriaService {

	private static final Pattern NOMBRE = Pattern.compile("^[\\p{L}\\p{N} ]+$");
	private static final String CODIGO = "SUBCATEGORIA";

	private final SubcategoriaRepository subcategorias;
	private final ProductoRepository productos;

	public SubcategoriaService(SubcategoriaRepository subcategorias, ProductoRepository productos) {
		this.subcategorias = subcategorias;
		this.productos = productos;
	}

	public record Resultado(int productosMovidos) {
	}

	@Transactional(readOnly = true)
	public List<SubcategoriaResponse> listar(UsuarioActual yo, Categoria categoria) {
		ProductoService.exigirCategoria(yo, categoria);
		return calcular(categoria, productos.findByCategoria(categoria));
	}

	@Transactional
	public Resultado administrar(UsuarioActual yo, SubcategoriaRequest datos) {
		Categoria categoria = ProductoService.categoriaValida(datos.categoria());
		ProductoService.exigirCategoria(yo, categoria);
		List<Producto> deLaCategoria = productos.findByCategoria(categoria);
		List<SubcategoriaResponse> existentes = calcular(categoria, deLaCategoria);
		String accion = datos.accion() == null ? "" : datos.accion();
		switch (accion) {
			case "crear" -> {
				String nombre = nombreValido(datos.nombre(), "nombre");
				buscar(existentes, nombre).ifPresent(ya -> {
					throw BusinessException.conflict(CODIGO, "Ya existe \"" + ya.nombre() + "\"");
				});
				subcategorias.save(new Subcategoria(categoria, nombre));
				return new Resultado(0);
			}
			case "eliminar" -> {
				SubcategoriaResponse origen = buscar(existentes, datos.nombre()).orElseThrow(SubcategoriaService::yaNoExiste);
				if (origen.productos() > 0) {
					throw BusinessException.conflict(CODIGO, "\"" + origen.nombre() + "\" tiene " + origen.productos()
							+ " productos: muévelos o únela con otra primero");
				}
				quitarDeLaLista(categoria, origen.nombre());
				return new Resultado(0);
			}
			case "renombrar" -> {
				String nuevo = nombreValido(datos.a(), "a");
				SubcategoriaResponse origen = buscar(existentes, datos.de()).orElseThrow(SubcategoriaService::yaNoExiste);
				// Si el destino ya existe se unen y se usa su nombre tal como está escrito.
				String nombreFinal = buscar(existentes, nuevo)
						.filter(d -> !misma(d.nombre(), origen.nombre()))
						.map(SubcategoriaResponse::nombre)
						.orElse(nuevo);
				int movidos = 0;
				for (Producto p : deLaCategoria) {
					if (p.getSubcategoria() != null && misma(p.getSubcategoria(), origen.nombre())) {
						p.setSubcategoria(nombreFinal);
						movidos++;
					}
				}
				quitarDeLaLista(categoria, origen.nombre());
				subcategorias.flush();
				boolean yaEsta = subcategorias.findByCategoria(categoria).stream()
						.anyMatch(s -> misma(s.getNombre(), nombreFinal));
				if (!yaEsta) {
					subcategorias.save(new Subcategoria(categoria, nombreFinal));
				}
				return new Resultado(movidos);
			}
			default -> throw FieldValidationException.of("accion", "Elige qué hacer con la subcategoría");
		}
	}

	private List<SubcategoriaResponse> calcular(Categoria categoria, List<Producto> deLaCategoria) {
		List<String> nombres = new ArrayList<>();
		subcategorias.findByCategoria(categoria).forEach(s -> agregar(nombres, s.getNombre()));
		deLaCategoria.forEach(p -> agregar(nombres, p.getSubcategoria()));
		Map<String, Integer> conteo = new LinkedHashMap<>();
		for (String n : nombres) {
			conteo.put(n, (int) deLaCategoria.stream()
					.filter(p -> p.getSubcategoria() != null && misma(p.getSubcategoria(), n))
					.count());
		}
		Collator espanol = Collator.getInstance(Locale.forLanguageTag("es"));
		return conteo.entrySet().stream()
				.map(e -> new SubcategoriaResponse(e.getKey(), e.getValue()))
				.sorted(Comparator.comparing(SubcategoriaResponse::nombre, espanol))
				.toList();
	}

	private void quitarDeLaLista(Categoria categoria, String nombre) {
		subcategorias.findByCategoria(categoria).stream()
				.filter(s -> misma(s.getNombre(), nombre))
				.forEach(subcategorias::delete);
	}

	private static void agregar(List<String> nombres, String nombre) {
		if (nombre != null && nombres.stream().noneMatch(n -> misma(n, nombre))) {
			nombres.add(nombre);
		}
	}

	private static Optional<SubcategoriaResponse> buscar(List<SubcategoriaResponse> lista, String nombre) {
		return nombre == null ? Optional.empty() : lista.stream().filter(s -> misma(s.nombre(), nombre)).findFirst();
	}

	private static boolean misma(String a, String b) {
		return Textos.normalizar(a).equals(Textos.normalizar(b));
	}

	/** "  útiles   escolares " → "útiles escolares". Solo letras, números y espacios. */
	private static String nombreValido(String valor, String campo) {
		String nombre = Textos.limpiar(valor);
		if (nombre == null || nombre.length() < 2) {
			throw FieldValidationException.of(campo, "Escribe el nombre");
		}
		if (nombre.length() > 60) {
			throw FieldValidationException.of(campo, "Máximo 60 caracteres");
		}
		if (!NOMBRE.matcher(nombre).matches()) {
			throw FieldValidationException.of(campo, "Solo letras, números y espacios");
		}
		return nombre;
	}

	private static BusinessException yaNoExiste() {
		return BusinessException.conflict(CODIGO, "Esa subcategoría ya no existe");
	}
}
