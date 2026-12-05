package gt.pccoca.backend.proveedores.service;

import gt.pccoca.backend.productos.entity.Categoria;
import gt.pccoca.backend.productos.entity.Presentacion;
import gt.pccoca.backend.productos.entity.Producto;
import gt.pccoca.backend.productos.repository.ProductoRepository;
import gt.pccoca.backend.productos.service.ProductoService;
import gt.pccoca.backend.proveedores.dto.DetalleProveedor;
import gt.pccoca.backend.proveedores.dto.ProductoDeProveedor;
import gt.pccoca.backend.proveedores.dto.ProveedorRequest;
import gt.pccoca.backend.proveedores.dto.ProveedorResponse;
import gt.pccoca.backend.proveedores.dto.ResumenProveedor;
import gt.pccoca.backend.proveedores.entity.Proveedor;
import gt.pccoca.backend.proveedores.repository.ProveedorRepository;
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
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Proveedores (Paola y Oscar). Cada uno ve los que surten SUS categorías (Paola: Librería y
 * Varios; Oscar: Tecnología); los que surten de las dos los ven ambos. Lo del otro responde 404.
 * Nunca se borran: se inactivan. Las compras, los reclamos y los pedidos se agregan en el PR de
 * compras sobre esta misma tabla.
 */
@Service
public class ProveedorService {

	private static final Pattern NIT = Pattern.compile("^(\\d{1,12}-?[\\dK]|CF)$");
	private static final Pattern TELEFONO = Pattern.compile("^\\d{4}-?\\d{4}$");
	private static final Pattern CORREO = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

	private final ProveedorRepository proveedores;
	private final ProductoRepository productos;

	public ProveedorService(ProveedorRepository proveedores, ProductoRepository productos) {
		this.proveedores = proveedores;
		this.productos = productos;
	}

	/** Los activos, para elegir en el producto y en las compras. */
	@Transactional(readOnly = true)
	public List<ProveedorResponse> activos(UsuarioActual yo) {
		return ordenados(proveedores.findByActivoTrue()).stream()
				.filter(p -> esSuyo(yo, p))
				.map(ProveedorResponse::de)
				.toList();
	}

	@Transactional(readOnly = true)
	public List<ResumenProveedor> resumen(UsuarioActual yo) {
		return ordenados(proveedores.findAll()).stream()
				.filter(p -> esSuyo(yo, p))
				.map(p -> ResumenProveedor.sinCompras(ProveedorResponse.de(p)))
				.toList();
	}

	@Transactional(readOnly = true)
	public DetalleProveedor detalle(UsuarioActual yo, UUID id) {
		Proveedor proveedor = suyo(yo, id);
		return new DetalleProveedor(ResumenProveedor.sinCompras(ProveedorResponse.de(proveedor)), List.of(), List.of(),
				0, (int) productos.countByProveedorId(id), List.of(), productosDe(proveedor, Categoria.de(yo.rol())));
	}

	/** Lo que se le compra a cada proveedor activo (para "Nuevo pedido"), por id de proveedor. */
	@Transactional(readOnly = true)
	public Map<UUID, List<ProductoDeProveedor>> productosPorProveedor(UsuarioActual yo) {
		List<Categoria> categorias = Categoria.de(yo.rol());
		Map<UUID, List<ProductoDeProveedor>> mapa = new LinkedHashMap<>();
		for (Proveedor p : ordenados(proveedores.findByActivoTrue())) {
			if (esSuyo(yo, p)) {
				mapa.put(p.getId(), productosDe(p, categorias));
			}
		}
		return mapa;
	}

	@Transactional
	public ProveedorResponse crear(UsuarioActual yo, ProveedorRequest datos) {
		Proveedor proveedor = new Proveedor();
		aplicar(yo, proveedor, datos, null);
		return ProveedorResponse.de(proveedores.save(proveedor));
	}

	/** Los campos opcionales que se dejan vacíos se borran. */
	@Transactional
	public ProveedorResponse editar(UsuarioActual yo, UUID id, ProveedorRequest datos) {
		Proveedor proveedor = suyo(yo, id);
		aplicar(yo, proveedor, datos, id);
		return ProveedorResponse.de(proveedor);
	}

	/** Inactivar (deja de salir al registrar compras y en el producto) o reactivar. */
	@Transactional
	public void cambiarActivo(UsuarioActual yo, UUID id, boolean activo) {
		suyo(yo, id).setActivo(activo);
	}

	/** ¿Surte alguna de las categorías de este admin? */
	public static boolean esSuyo(UsuarioActual yo, Proveedor p) {
		return p.getSurte().stream().anyMatch(c -> c.laAdministra(yo.rol()));
	}

	/** El proveedor, si surte algo de este admin; si no existe o no le toca: 404. */
	private Proveedor suyo(UsuarioActual yo, UUID id) {
		return proveedores.findById(id)
				.filter(p -> esSuyo(yo, p))
				.orElseThrow(() -> BusinessException.notFound("Ese proveedor ya no existe"));
	}

	/**
	 * Lo que tiene asignado este proveedor, con su costo guardado. Cuando existan las compras se
	 * sumará lo que alguna vez se le compró, su último costo y lo que cobran los demás.
	 */
	private List<ProductoDeProveedor> productosDe(Proveedor proveedor, List<Categoria> categorias) {
		return ProductoService.ordenados(productos.findByProveedorId(proveedor.getId())).stream()
				.filter(p -> p.isActivo() && categorias.contains(p.getCategoria()))
				.map(ProveedorService::productoDe)
				.toList();
	}

	private static ProductoDeProveedor productoDe(Producto p) {
		Presentacion presentacion = p.esFraccionable() ? Presentacion.PAQUETE : Presentacion.UNIDAD;
		return new ProductoDeProveedor(p.getId(), p.getNombre(), p.getCodigo(), presentacion, p.getNombrePaquete(),
				presentacion == Presentacion.PAQUETE ? p.getCostoPaquete() : p.getCosto(), null, p.nivelParaPedir(),
				p.unidadesTotales() <= 0, List.of());
	}

	private void aplicar(UsuarioActual yo, Proveedor p, ProveedorRequest d, UUID excluir) {
		Map<String, String> f = new LinkedHashMap<>();
		String nombre = Textos.limpiar(d.nombre());
		if (nombre == null || nombre.length() < 2) {
			f.put("nombre", "Escribe el nombre");
		} else if (nombre.length() > 80) {
			f.put("nombre", "Máximo 80 caracteres");
		}
		String nit = Textos.vacioANull(d.nit());
		nit = nit == null ? null : nit.toUpperCase(Locale.ROOT);
		if (nit != null && !NIT.matcher(nit).matches()) {
			f.put("nit", "NIT no válido (ej. 4492019-2)");
		}
		String telefono = Textos.vacioANull(d.telefono());
		if (telefono != null && !TELEFONO.matcher(telefono).matches()) {
			f.put("telefono", "Teléfono de 8 dígitos");
		}
		String correo = Textos.vacioANull(d.correo());
		if (correo != null && (correo.length() > 120 || !CORREO.matcher(correo).matches())) {
			f.put("correo", "Correo no válido");
		}
		largo(f, "contacto", d.contacto(), 80);
		largo(f, "direccion", d.direccion(), 160);
		largo(f, "notas", d.notas(), 300);
		List<Integer> dias = d.diasVisita() == null ? List.of() : d.diasVisita();
		if (dias.size() > 7 || dias.stream().anyMatch(x -> x == null || x < 0 || x > 6)) {
			f.put("diasVisita", "Días de visita no válidos");
		}
		List<Categoria> surte = new ArrayList<>();
		for (String c : d.surte() == null ? List.<String>of() : d.surte()) {
			try {
				surte.add(Categoria.desde(c));
			} catch (IllegalArgumentException ex) {
				f.put("surte", "Elige qué surte");
			}
		}
		// Tiene que surtir algo de quien lo guarda; si no, dejaría de verlo.
		if (surte.isEmpty()) {
			f.put("surte", "Elige qué surte");
		} else if (surte.stream().noneMatch(c -> c.laAdministra(yo.rol()))) {
			f.put("surte", "Marca al menos una de tus categorías");
		}
		if (!f.isEmpty()) {
			throw new FieldValidationException(f);
		}
		proveedores.findByNombreNormalizado(Textos.normalizar(nombre))
				.filter(otro -> !otro.getId().equals(excluir))
				.ifPresent(otro -> {
					throw BusinessException.conflict("PROVEEDOR_REPETIDO", "Ya existe \"" + otro.getNombre() + "\"");
				});
		p.setNombre(nombre);
		p.setNit(nit);
		p.setContacto(Textos.vacioANull(d.contacto()));
		p.setTelefono(telefono == null ? null : telefono.replace("-", "").replaceFirst("(\\d{4})(\\d{4})", "$1-$2"));
		p.setCorreo(correo == null ? null : correo.toLowerCase(Locale.ROOT));
		p.setDireccion(Textos.vacioANull(d.direccion()));
		p.setDiasVisita(dias.stream().distinct().sorted().toList());
		p.setSurte(surte.stream().distinct().toList());
		p.setNotas(Textos.vacioANull(d.notas()));
	}

	private static void largo(Map<String, String> f, String campo, String valor, int max) {
		if (valor != null && valor.strip().length() > max) {
			f.put(campo, "Máximo " + max + " caracteres");
		}
	}

	private static List<Proveedor> ordenados(List<Proveedor> lista) {
		Collator espanol = Collator.getInstance(Locale.forLanguageTag("es"));
		List<Proveedor> copia = new ArrayList<>(lista);
		copia.sort(Comparator.comparing(Proveedor::getNombre, espanol));
		return copia;
	}
}
