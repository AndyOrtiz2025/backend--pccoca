package gt.pccoca.backend.proveedores.service;

import gt.pccoca.backend.compras.dto.CompraResponse;
import gt.pccoca.backend.compras.dto.ReclamoResponse;
import gt.pccoca.backend.compras.entity.Compra;
import gt.pccoca.backend.compras.entity.EstadoReclamo;
import gt.pccoca.backend.compras.entity.LineaCompra;
import gt.pccoca.backend.compras.entity.Reclamo;
import gt.pccoca.backend.compras.repository.CompraRepository;
import gt.pccoca.backend.compras.repository.ReclamoRepository;
import gt.pccoca.backend.pedidos.repository.PedidoRepository;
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
import gt.pccoca.backend.shared.money.Dinero;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import java.math.BigDecimal;
import java.text.Collator;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Proveedores (Paola y Oscar). Cada uno ve los que surten SUS categorías (Paola: Librería y
 * Varios; Oscar: Tecnología); los que surten de las dos los ven ambos. Lo del otro responde 404.
 * Nunca se borran: se inactivan. Las compras, reclamos y pedidos que se ven son los de quien
 * pregunta.
 */
@Service
public class ProveedorService {

	private static final Pattern NIT = Pattern.compile("^(\\d{1,12}-?[\\dK]|CF)$");
	private static final Pattern TELEFONO = Pattern.compile("^\\d{4}-?\\d{4}$");
	private static final Pattern CORREO = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

	private final ProveedorRepository proveedores;
	private final ProductoRepository productos;
	private final CompraRepository compras;
	private final ReclamoRepository reclamos;
	private final PedidoRepository pedidos;
	private final HoraGuatemala hora;

	public ProveedorService(ProveedorRepository proveedores, ProductoRepository productos, CompraRepository compras,
			ReclamoRepository reclamos, PedidoRepository pedidos, HoraGuatemala hora) {
		this.proveedores = proveedores;
		this.productos = productos;
		this.compras = compras;
		this.reclamos = reclamos;
		this.pedidos = pedidos;
		this.hora = hora;
	}

	/** Los activos, para elegir en el producto y en las compras. */
	@Transactional(readOnly = true)
	public List<ProveedorResponse> activos(UsuarioActual yo) {
		return ordenados(proveedores.findByActivoTrue()).stream()
				.filter(p -> esSuyo(yo, p))
				.map(ProveedorResponse::de)
				.toList();
	}

	/** Cada proveedor con lo que le compró este admin en el mes y sus reclamos pendientes. */
	@Transactional(readOnly = true)
	public List<ResumenProveedor> resumen(UsuarioActual yo) {
		Map<UUID, List<Compra>> porProveedor = compras.findByAdmin(yo.rol().valor()).stream()
				.collect(Collectors.groupingBy(Compra::getProveedorId));
		Map<UUID, Long> pendientes = reclamos.findByAdminAndEstado(yo.rol().valor(), EstadoReclamo.PENDIENTE).stream()
				.collect(Collectors.groupingBy(Reclamo::getProveedorId, Collectors.counting()));
		return ordenados(proveedores.findAll()).stream()
				.filter(p -> esSuyo(yo, p))
				.map(p -> resumenDe(p, porProveedor.getOrDefault(p.getId(), List.of()),
						pendientes.getOrDefault(p.getId(), 0L).intValue()))
				.toList();
	}

	@Transactional(readOnly = true)
	public DetalleProveedor detalle(UsuarioActual yo, UUID id) {
		Proveedor proveedor = suyo(yo, id);
		String admin = yo.rol().valor();
		List<Compra> todas = compras.findByAdmin(admin);
		List<Compra> suyas = todas.stream()
				.filter(c -> c.getProveedorId().equals(id))
				.sorted(Comparator.comparing(Compra::getFecha).reversed())
				.toList();
		List<Reclamo> susReclamos = reclamos.findByAdminAndProveedorId(admin, id);

		Set<UUID> ids = new HashSet<>();
		suyas.forEach(c -> c.getLineas().forEach(l -> ids.add(l.getProductoId())));
		susReclamos.forEach(r -> ids.add(r.getProductoId()));
		Map<UUID, Producto> porId = productos.findAllById(ids).stream()
				.collect(Collectors.toMap(Producto::getId, Function.identity()));
		Function<UUID, CompraResponse.DatosProducto> datos = pid -> {
			Producto p = porId.get(pid);
			return p == null ? new CompraResponse.DatosProducto("Producto eliminado", "", null)
					: new CompraResponse.DatosProducto(p.getNombre(), p.getCodigo(), nombrePaquete(p));
		};
		Map<UUID, String> facturas = new HashMap<>();
		suyas.forEach(c -> facturas.put(c.getId(), c.getFactura()));

		List<ReclamoResponse> reclamosDetallados = susReclamos.stream()
				.sorted(Comparator.comparing((Reclamo r) -> r.getEstado() != EstadoReclamo.PENDIENTE)
						.thenComparing(Reclamo::getFecha, Comparator.reverseOrder()))
				.map(r -> {
					Producto p = porId.get(r.getProductoId());
					return ReclamoResponse.de(r, p == null ? "Producto eliminado" : p.getNombre(),
							p == null ? null : nombrePaquete(p), r.getCompraId() == null ? null : facturas.get(r.getCompraId()));
				})
				.toList();

		int anio = hora.hoy().getYear();
		// Lo que lo tiene asignado y lo que alguna vez se le compró.
		Set<UUID> surte = new HashSet<>();
		suyas.forEach(c -> c.getLineas().forEach(l -> surte.add(l.getProductoId())));
		productos.findByProveedorId(id).forEach(p -> surte.add(p.getId()));
		List<DetalleProveedor.PedidoAbierto> abiertos = pedidos.findByAdminAndProveedorIdOrderByFechaAsc(admin, id).stream()
				.filter(p -> p.estado().abierto())
				.map(p -> new DetalleProveedor.PedidoAbierto(p.getId(), p.getNumero(), p.getFecha(), p.porLlegar()))
				.toList();

		return new DetalleProveedor(resumenDe(proveedor, suyas, (int) susReclamos.stream()
				.filter(r -> r.getEstado() == EstadoReclamo.PENDIENTE).count()),
				suyas.stream().map(c -> CompraResponse.de(c, datos)).toList(), reclamosDetallados,
				(int) suyas.stream().filter(c -> HoraGuatemala.diaDe(c.getFecha()).getYear() == anio).count(),
				surte.size(), abiertos, productosDe(proveedor, Categoria.de(yo.rol()), todas));
	}

	/** Lo que se le compra a cada proveedor activo (para "Nuevo pedido"), por id de proveedor. */
	@Transactional(readOnly = true)
	public Map<UUID, List<ProductoDeProveedor>> productosPorProveedor(UsuarioActual yo) {
		List<Categoria> categorias = Categoria.de(yo.rol());
		List<Compra> todas = compras.findByAdmin(yo.rol().valor());
		Map<UUID, List<ProductoDeProveedor>> mapa = new LinkedHashMap<>();
		for (Proveedor p : ordenados(proveedores.findByActivoTrue())) {
			if (esSuyo(yo, p)) {
				mapa.put(p.getId(), productosDe(p, categorias, todas));
			}
		}
		return mapa;
	}

	private ResumenProveedor resumenDe(Proveedor p, List<Compra> susCompras, int reclamosPendientes) {
		var mes = HoraGuatemala.rangoDelMes(hora.mesActual());
		List<Compra> delMes = susCompras.stream()
				.filter(c -> !c.getFecha().isBefore(mes.desde()) && c.getFecha().isBefore(mes.hasta()))
				.toList();
		return ResumenProveedor.de(ProveedorResponse.de(p),
				susCompras.stream().map(Compra::getFecha).max(Comparator.naturalOrder()).orElse(null),
				Dinero.redondear(delMes.stream().map(Compra::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add)),
				delMes.size(), reclamosPendientes);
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

	/** Último costo de una compra (de un producto, en una presentación, a un proveedor). */
	private record Ultima(BigDecimal costo, Instant fecha) {
	}

	/**
	 * Todo lo que se le compra a un proveedor: lo que lo tiene asignado y lo que alguna vez se le
	 * compró. Con el último costo que nos dio y cuándo, y lo que cobraron los demás.
	 */
	private List<ProductoDeProveedor> productosDe(Proveedor proveedor, List<Categoria> categorias,
			List<Compra> todas) {
		UUID id = proveedor.getId();
		Map<String, Ultima> ultima = new HashMap<>();
		todas.stream().sorted(Comparator.comparing(Compra::getFecha)).forEach(c -> c.getLineas()
				.forEach(l -> ultima.put(clave(l.getProductoId(), l.getPresentacion(), c.getProveedorId()),
						new Ultima(l.getCostoUnitario(), c.getFecha()))));
		List<LineaCompra> lePedimos = todas.stream()
				.filter(c -> c.getProveedorId().equals(id))
				.flatMap(c -> c.getLineas().stream())
				.toList();
		Set<UUID> comprados = lePedimos.stream().map(LineaCompra::getProductoId).collect(Collectors.toSet());

		Map<UUID, Producto> candidatos = new LinkedHashMap<>();
		productos.findByProveedorId(id).forEach(p -> candidatos.put(p.getId(), p));
		productos.findAllById(comprados).forEach(p -> candidatos.putIfAbsent(p.getId(), p));
		Map<UUID, String> nombres = proveedores.findAll().stream()
				.collect(Collectors.toMap(Proveedor::getId, Proveedor::getNombre));

		return ProductoService.ordenados(new ArrayList<>(candidatos.values())).stream()
				.filter(p -> p.isActivo() && categorias.contains(p.getCategoria()))
				.map(p -> {
					Presentacion presentacion = lePedimos.stream()
							.filter(l -> l.getProductoId().equals(p.getId()))
							.map(LineaCompra::getPresentacion)
							.distinct()
							.max(Comparator.comparing((Presentacion pr) -> ultima.get(clave(p.getId(), pr, id)).fecha()))
							.orElse(p.esFraccionable() ? Presentacion.PAQUETE : Presentacion.UNIDAD);
					Ultima mia = ultima.get(clave(p.getId(), presentacion, id));
					String prefijo = p.getId() + "|" + presentacion.valor() + "|";
					List<ProductoDeProveedor.Otro> otros = ultima.entrySet().stream()
							.filter(e -> e.getKey().startsWith(prefijo) && !e.getKey().equals(prefijo + id))
							.map(e -> {
								UUID otro = UUID.fromString(e.getKey().substring(prefijo.length()));
								return new ProductoDeProveedor.Otro(otro, nombres.getOrDefault(otro, "Otro"),
										e.getValue().costo(), e.getValue().fecha());
							})
							.sorted(Comparator.comparing(ProductoDeProveedor.Otro::fecha).reversed())
							.toList();
					BigDecimal guardado = presentacion == Presentacion.PAQUETE ? p.getCostoPaquete() : p.getCosto();
					return new ProductoDeProveedor(p.getId(), p.getNombre(), p.getCodigo(), presentacion,
							nombrePaquete(p), mia == null ? guardado : mia.costo(), mia == null ? null : mia.fecha(),
							p.nivelParaPedir(), p.unidadesTotales() <= 0, otros);
				})
				.toList();
	}

	private static String clave(UUID producto, Presentacion presentacion, UUID proveedor) {
		return producto + "|" + presentacion.valor() + "|" + proveedor;
	}

	private static String nombrePaquete(Producto p) {
		return p.esFraccionable() ? p.getNombrePaquete() : null;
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
