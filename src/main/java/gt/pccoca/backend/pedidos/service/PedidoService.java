package gt.pccoca.backend.pedidos.service;

import gt.pccoca.backend.compras.dto.CompraRequest;
import gt.pccoca.backend.compras.dto.ResultadoCompra;
import gt.pccoca.backend.compras.service.CompraService;
import gt.pccoca.backend.compras.service.Revisar;
import gt.pccoca.backend.inventario.service.InventarioService;
import gt.pccoca.backend.pedidos.dto.EstadoRespuesta;
import gt.pccoca.backend.pedidos.dto.PedidoRequest;
import gt.pccoca.backend.pedidos.dto.PedidoResponse;
import gt.pccoca.backend.pedidos.dto.PendienteAnterior;
import gt.pccoca.backend.pedidos.dto.RecibirPedidoRequest;
import gt.pccoca.backend.pedidos.dto.ResultadoRecepcion;
import gt.pccoca.backend.pedidos.dto.ResumenPedido;
import gt.pccoca.backend.pedidos.entity.EstadoLineaPedido;
import gt.pccoca.backend.pedidos.entity.EstadoPedido;
import gt.pccoca.backend.pedidos.entity.LineaPedido;
import gt.pccoca.backend.pedidos.entity.Pedido;
import gt.pccoca.backend.pedidos.entity.RecepcionPedido;
import gt.pccoca.backend.pedidos.repository.PedidoRepository;
import gt.pccoca.backend.productos.entity.Presentacion;
import gt.pccoca.backend.productos.entity.Producto;
import gt.pccoca.backend.productos.repository.ProductoRepository;
import gt.pccoca.backend.proveedores.dto.ProveedorResponse;
import gt.pccoca.backend.proveedores.entity.Proveedor;
import gt.pccoca.backend.proveedores.repository.ProveedorRepository;
import gt.pccoca.backend.shared.counters.ContadorDocumentoService;
import gt.pccoca.backend.shared.counters.TipoDocumento;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.idempotency.IdempotenciaService;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pedidos al proveedor (Paola y Oscar, cada uno los suyos). Al revisar el paquete, lo que vino se
 * registra como compra (con la misma lógica de Registrar compra) y lo que no vino sigue
 * pendiente para la próxima entrega.
 */
@Service
public class PedidoService {

	public static final int MAX_LINEAS = 150;
	private static final String NO_EXISTE = "Ese pedido ya no existe";

	private final PedidoRepository pedidos;
	private final ProveedorRepository proveedores;
	private final ProductoRepository productos;
	private final CompraService compras;
	private final ContadorDocumentoService contadores;
	private final IdempotenciaService idempotencia;
	private final HoraGuatemala hora;

	public PedidoService(PedidoRepository pedidos, ProveedorRepository proveedores, ProductoRepository productos,
			CompraService compras, ContadorDocumentoService contadores, IdempotenciaService idempotencia,
			HoraGuatemala hora) {
		this.pedidos = pedidos;
		this.proveedores = proveedores;
		this.productos = productos;
		this.compras = compras;
		this.contadores = contadores;
		this.idempotencia = idempotencia;
		this.hora = hora;
	}

	// ─── Consultas ───

	@Transactional(readOnly = true)
	public List<ResumenPedido> listar(UsuarioActual yo) {
		Map<UUID, String> nombres = proveedores.findAll().stream()
				.collect(Collectors.toMap(Proveedor::getId, Proveedor::getNombre));
		return pedidos.findByAdminOrderByFechaDesc(yo.rol().valor()).stream()
				.map(p -> new ResumenPedido(p.getId(), p.getNumero(), p.getProveedorId(),
						nombres.getOrDefault(p.getProveedorId(), "Proveedor"), p.getFecha(), p.getCreadoPor(), p.estado(),
						(int) p.getLineas().stream().filter(l -> l.getEstado() != EstadoLineaPedido.MOVIDA).count(),
						p.porLlegar(),
						p.getRecepciones().isEmpty() ? null : p.getRecepciones().getLast().getFecha()))
				.toList();
	}

	@Transactional(readOnly = true)
	public PedidoResponse detalle(UsuarioActual yo, UUID id) {
		Pedido pedido = pedidos.findById(id).filter(p -> esMio(yo, p)).orElseThrow(PedidoService::noExiste);
		Proveedor proveedor = proveedores.findById(pedido.getProveedorId()).orElseThrow(PedidoService::noExiste);
		return PedidoResponse.detalle(pedido, ProveedorResponse.de(proveedor), detallador(pedido.getLineas()));
	}

	/** Lo que falta de pedidos anteriores a ese proveedor, del más viejo al más nuevo. */
	@Transactional(readOnly = true)
	public List<PendienteAnterior> pendientesAnteriores(UsuarioActual yo, UUID proveedorId, UUID excepto) {
		List<Pedido> anteriores = pedidos.findByAdminAndProveedorIdOrderByFechaAsc(yo.rol().valor(), proveedorId).stream()
				.filter(p -> !p.getId().equals(excepto))
				.toList();
		List<LineaPedido> faltantes = anteriores.stream()
				.flatMap(p -> p.getLineas().stream())
				.filter(l -> l.faltan() > 0)
				.toList();
		Function<LineaPedido, PedidoResponse.Linea> detallar = detallador(faltantes);
		return faltantes.stream()
				.map(l -> new PendienteAnterior(l.getPedido().getId(), l.getPedido().getNumero(), l.getPedido().getFecha(),
						detallar.apply(l)))
				.toList();
	}

	// ─── Crear, editar, recibir, cerrar ───

	/** Nuevo pedido. Lo que se trae de pedidos anteriores queda allá como "pasó al P-000X". */
	@Transactional
	public PedidoResponse crear(UsuarioActual yo, PedidoRequest datos) {
		revisar(datos);
		Proveedor proveedor = proveedorActivo(yo, datos.proveedorId());
		Map<UUID, Pedido> anteriores = bloquear(idsTraidos(datos));
		List<LineaPedido> lineas = armar(yo, proveedor, datos, null, anteriores);
		Pedido pedido = new Pedido(contadores.siguienteNumero(TipoDocumento.PEDIDO), proveedor.getId(),
				yo.rol().valor(), hora.ahora(), yo.id(), yo.nombre());
		pedido.setNotas(Revisar.opcional(datos.notas(), 300));
		lineas.forEach(pedido::agregar);
		pedidos.save(pedido);
		mover(datos, anteriores, pedido.getNumero());
		return PedidoResponse.de(pedido);
	}

	/** Editar: solo mientras no ha llegado nada. El proveedor no cambia. */
	@Transactional
	public PedidoResponse editar(UsuarioActual yo, UUID id, PedidoRequest datos) {
		revisar(datos);
		Set<UUID> ids = idsTraidos(datos);
		ids.add(id);
		// El pedido y los anteriores de los que se trae algo, bloqueados en orden.
		Map<UUID, Pedido> bloqueados = bloquear(ids);
		Pedido pedido = Optional.ofNullable(bloqueados.get(id)).filter(p -> esMio(yo, p))
				.orElseThrow(PedidoService::noExiste);
		if (!pedido.getRecepciones().isEmpty() || pedido.estado() != EstadoPedido.PENDIENTE) {
			throw BusinessException.conflict("PEDIDO_NO_EDITABLE",
					"Este pedido ya no se puede editar: ya se revisó un paquete");
		}
		if (!pedido.getProveedorId().toString().equals(datos.proveedorId())) {
			throw Revisar.invalido("El proveedor de un pedido no se cambia");
		}
		Proveedor proveedor = proveedorActivo(yo, datos.proveedorId());
		List<LineaPedido> lineas = armar(yo, proveedor, datos, id, bloqueados);
		pedido.reemplazarPendientes(lineas);
		pedido.setNotas(Revisar.opcional(datos.notas(), 300));
		mover(datos, bloqueados, pedido.getNumero());
		// Para que las líneas nuevas ya lleven su id en la respuesta.
		return PedidoResponse.de(pedidos.saveAndFlush(pedido));
	}

	/**
	 * Revisar paquete: lo que vino se registra como compra (suma al stock, último costo, reclamos
	 * por lo dañado); lo que no se marcó sigue pendiente. Todo o nada.
	 */
	@Transactional
	public ResultadoRecepcion recibir(UsuarioActual yo, UUID id, RecibirPedidoRequest datos, String clave) {
		revisar(datos);
		return idempotencia.ejecutar(yo.id(), "recibir-pedido", clave, datos, ResultadoRecepcion.class,
				() -> recibirSinClave(yo, id, datos));
	}

	/** Ya no esperar nada más: lo pendiente queda como "ya no se pide". */
	@Transactional
	public EstadoRespuesta cerrar(UsuarioActual yo, UUID id) {
		Pedido pedido = propioAbierto(yo, id);
		pedido.getLineas().stream().filter(l -> l.getEstado() == EstadoLineaPedido.PENDIENTE)
				.forEach(LineaPedido::cancelar);
		return new EstadoRespuesta(pedido.estado());
	}

	private ResultadoRecepcion recibirSinClave(UsuarioActual yo, UUID id, RecibirPedidoRequest datos) {
		Pedido pedido = propioAbierto(yo, id);
		Map<String, LineaPedido> porId = new HashMap<>();
		pedido.getLineas().forEach(l -> porId.put(l.getId().toString(), l));
		Function<String, LineaPedido> pendiente = lineaId -> Optional.ofNullable(porId.get(lineaId))
				.filter(l -> l.getEstado() == EstadoLineaPedido.PENDIENTE)
				.orElseThrow(() -> BusinessException.conflict("LINEA_NO_PENDIENTE",
						"Uno de los productos ya no está pendiente en este pedido"));

		List<RecibirPedidoRequest.Linea> recibidas = datos.lineas() == null ? List.of() : datos.lineas();
		List<String> cancelar = datos.cancelar() == null ? List.of() : datos.cancelar();
		Set<String> vistas = new HashSet<>();
		for (String lineaId : concat(recibidas.stream().map(RecibirPedidoRequest.Linea::lineaId).toList(), cancelar)) {
			if (!vistas.add(lineaId)) {
				throw Revisar.invalido("Un producto está repetido");
			}
		}

		List<CompraRequest.Linea> lineasCompra = new ArrayList<>();
		List<String> productosDeLinea = new ArrayList<>();
		for (RecibirPedidoRequest.Linea r : recibidas) {
			LineaPedido l = pendiente.apply(r.lineaId());
			String productoId = l.getProductoId() != null ? l.getProductoId().toString() : r.productoId();
			if (productoId == null) {
				throw Revisar.invalido("Crea el producto \"" + l.getNombre() + "\" antes de recibirlo");
			}
			if (l.getProductoId() != null && r.productoId() != null && !r.productoId().equals(productoId)) {
				throw Revisar.invalido("El producto de \"" + l.getNombre() + "\" no coincide");
			}
			if (l.getProductoId() != null && !l.getPresentacion().valor().equals(r.presentacion())) {
				throw Revisar.invalido(l.getNombre() + " se pidió "
						+ (l.getPresentacion() == Presentacion.PAQUETE ? "por caja" : "por unidad"));
			}
			productosDeLinea.add(productoId);
			lineasCompra.add(new CompraRequest.Linea(productoId, r.presentacion(), r.buenas(), r.danadas(),
					r.costoUnitario(), r.motivoDano()));
		}
		List<LineaPedido> aCancelar = cancelar.stream().map(pendiente).toList();

		ResultadoCompra compra = null;
		if (!lineasCompra.isEmpty()) {
			// La compra revisa todo antes de guardar: si falla, el pedido tampoco cambia.
			compra = compras.registrarDentro(yo,
					new CompraRequest(pedido.getProveedorId().toString(), datos.fecha(), datos.factura(), lineasCompra));
		}

		for (int i = 0; i < recibidas.size(); i++) {
			RecibirPedidoRequest.Linea r = recibidas.get(i);
			LineaPedido l = porId.get(r.lineaId());
			if (l.getProductoId() == null) {
				UUID productoId = UUID.fromString(productosDeLinea.get(i));
				String nombre = productos.findById(productoId).map(Producto::getNombre).orElse(l.getNombre());
				l.asignarProducto(productoId, nombre, Presentacion.desde(r.presentacion()));
			}
			l.recibir(r.buenas() + r.danadas(), Boolean.TRUE.equals(r.noEsperarResto()));
		}
		aCancelar.forEach(LineaPedido::cancelar);
		if (compra != null) {
			pedido.agregar(new RecepcionPedido(compra.compra().fecha(), yo.nombre(), compra.compra().id(),
					compra.compra().total(), compra.compra().factura()));
		}
		return new ResultadoRecepcion(
				compra == null ? null : new ResultadoRecepcion.Compra(compra.compra().id(), compra.compra().total()),
				compra == null ? List.of() : compra.avisos(), compra == null ? 0 : compra.reclamos(), pedido.estado());
	}

	// ─── Ayudas ───

	private static boolean esMio(UsuarioActual yo, Pedido p) {
		return p.getAdmin().equals(yo.rol().valor());
	}

	private static BusinessException noExiste() {
		return BusinessException.notFound(NO_EXISTE);
	}

	private Pedido propioAbierto(UsuarioActual yo, UUID id) {
		Pedido pedido = pedidos.findConBloqueo(id).filter(p -> esMio(yo, p)).orElseThrow(PedidoService::noExiste);
		if (!pedido.estado().abierto()) {
			throw BusinessException.conflict("PEDIDO_CERRADO", "Este pedido ya está cerrado");
		}
		return pedido;
	}

	private Proveedor proveedorActivo(UsuarioActual yo, String id) {
		Proveedor proveedor = compras.proveedorDe(yo, id);
		if (!proveedor.isActivo()) {
			throw BusinessException.conflict("PROVEEDOR_INACTIVO", "Ese proveedor está inactivo");
		}
		return proveedor;
	}

	private Map<UUID, Pedido> bloquear(Set<UUID> ids) {
		return ids.isEmpty() ? new HashMap<>()
				: pedidos.findConBloqueoOrdenados(ids).stream()
						.collect(Collectors.toMap(Pedido::getId, Function.identity()));
	}

	private static Set<UUID> idsTraidos(PedidoRequest datos) {
		Set<UUID> ids = new LinkedHashSet<>();
		for (PedidoRequest.Linea l : datos.lineas()) {
			if (l.traerDe() != null) {
				ids.add(Revisar.id(l.traerDe().pedidoId(), traidoNoDisponible(l.nombre())));
			}
		}
		return ids;
	}

	private static BusinessException traidoNoDisponible(String nombre) {
		return BusinessException.conflict("PENDIENTE_NO_DISPONIBLE",
				"Lo pendiente de " + (nombre == null ? "ese producto" : nombre) + " ya no está disponible");
	}

	/** Revisa las líneas de un pedido nuevo o editado y las arma (sin guardar nada todavía). */
	private List<LineaPedido> armar(UsuarioActual yo, Proveedor proveedor, PedidoRequest datos, UUID excepto,
			Map<UUID, Pedido> anteriores) {
		Set<UUID> ids = datos.lineas().stream()
				.filter(l -> l.productoId() != null)
				.map(l -> Revisar.id(l.productoId(), BusinessException.conflict("PRODUCTO_NO_DISPONIBLE",
						"Uno de los productos ya no existe")))
				.collect(Collectors.toSet());
		Map<UUID, Producto> porId = productos.findAllById(ids).stream()
				.filter(p -> p.getCategoria().laAdministra(yo.rol()))
				.collect(Collectors.toMap(Producto::getId, Function.identity()));
		Set<String> vistos = new HashSet<>();
		List<LineaPedido> lineas = new ArrayList<>();
		for (PedidoRequest.Linea l : datos.lineas()) {
			Presentacion presentacion = Presentacion.desde(l.presentacion());
			String nombre = Revisar.opcional(l.nombre(), 80);
			UUID productoId = null;
			if (l.productoId() != null) {
				Producto p = porId.get(UUID.fromString(l.productoId()));
				if (p == null) {
					throw BusinessException.conflict("PRODUCTO_NO_DISPONIBLE", "Uno de los productos ya no existe");
				}
				if (presentacion == Presentacion.PAQUETE && !p.esFraccionable()) {
					throw Revisar.invalido(p.getNombre() + " no se maneja por caja");
				}
				if (!vistos.add(p.getId() + "|" + presentacion.valor())) {
					throw Revisar.invalido(p.getNombre() + " está repetido en la lista: suma las cantidades");
				}
				productoId = p.getId();
				nombre = p.getNombre();
			}
			if (l.traerDe() != null) {
				Pedido anterior = anteriores.get(UUID.fromString(l.traerDe().pedidoId()));
				Optional<LineaPedido> linea = anterior == null ? Optional.empty()
						: anterior.getLineas().stream().filter(x -> x.getId().toString().equals(l.traerDe().lineaId()))
								.findFirst();
				if (anterior == null || linea.isEmpty() || anterior.getId().equals(excepto) || !esMio(yo, anterior)
						|| !anterior.getProveedorId().equals(proveedor.getId()) || linea.get().faltan() == 0) {
					throw traidoNoDisponible(nombre);
				}
			}
			lineas.add(new LineaPedido(productoId, nombre, presentacion, l.cantidad()));
		}
		return lineas;
	}

	/** Lo traído de pedidos anteriores queda allá como "pasó al P-000X". */
	private static void mover(PedidoRequest datos, Map<UUID, Pedido> anteriores, String numero) {
		for (PedidoRequest.Linea l : datos.lineas()) {
			if (l.traerDe() != null) {
				anteriores.get(UUID.fromString(l.traerDe().pedidoId())).getLineas().stream()
						.filter(x -> x.getId().toString().equals(l.traerDe().lineaId()))
						.findFirst()
						.ifPresent(x -> x.mover(numero));
			}
		}
	}

	/** Cada línea con su producto: código, categoría, cómo está el stock hoy y el último costo. */
	private Function<LineaPedido, PedidoResponse.Linea> detallador(List<LineaPedido> lineas) {
		Set<UUID> ids = lineas.stream().map(LineaPedido::getProductoId).filter(x -> x != null).collect(Collectors.toSet());
		Map<UUID, Producto> porId = productos.findAllById(ids).stream()
				.collect(Collectors.toMap(Producto::getId, Function.identity()));
		return l -> {
			PedidoResponse.Linea base = PedidoResponse.Linea.de(l);
			Producto p = l.getProductoId() == null ? null : porId.get(l.getProductoId());
			if (p != null) {
				base = base.con(p.getCodigo(), p.getCategoria(), p.esFraccionable() ? p.getNombrePaquete() : null,
						p.getUnidadesPorPaquete(), InventarioService.describirStock(p),
						l.getPresentacion() == Presentacion.PAQUETE ? p.getCostoPaquete() : p.getCosto());
			}
			return base.conFaltan(l.faltan());
		};
	}

	private static List<String> concat(List<String> a, List<String> b) {
		List<String> todo = new ArrayList<>(a);
		todo.addAll(b);
		return todo;
	}

	// ─── La forma de lo que llegó (lo mismo que valida el front) ───

	private static void revisar(PedidoRequest d) {
		if (d == null || d.proveedorId() == null || d.proveedorId().isBlank()) {
			throw Revisar.invalido("Elige el proveedor");
		}
		Revisar.opcional(d.notas(), 300);
		if (d.lineas() == null || d.lineas().isEmpty()) {
			throw Revisar.invalido("Agrega al menos un producto");
		}
		if (d.lineas().size() > MAX_LINEAS) {
			throw Revisar.invalido("Máximo 150 productos por pedido");
		}
		for (PedidoRequest.Linea l : d.lineas()) {
			if (l == null) {
				throw Revisar.invalido("Agrega al menos un producto");
			}
			if (!Revisar.esPresentacion(l.presentacion())) {
				throw Revisar.invalido("Elige si es por unidad o por caja");
			}
			Revisar.cantidad(l.cantidad(), 1);
			if (l.productoId() == null && Revisar.opcional(l.nombre(), 80) == null) {
				throw Revisar.invalido("Escribe el nombre del producto");
			}
			Revisar.opcional(l.nombre(), 80);
			if (l.traerDe() != null && (l.traerDe().pedidoId() == null || l.traerDe().lineaId() == null)) {
				throw traidoNoDisponible(l.nombre());
			}
		}
	}

	private static void revisar(RecibirPedidoRequest d) {
		if (d == null) {
			throw Revisar.invalido("Marca lo que vino o lo que ya no se pide");
		}
		Revisar.fecha(d.fecha());
		Revisar.opcional(d.factura(), 40);
		List<RecibirPedidoRequest.Linea> lineas = d.lineas() == null ? List.of() : d.lineas();
		List<String> cancelar = d.cancelar() == null ? List.of() : d.cancelar();
		if (lineas.size() > MAX_LINEAS || cancelar.size() > MAX_LINEAS) {
			throw Revisar.invalido("Máximo 150 productos por pedido");
		}
		if (lineas.isEmpty() && cancelar.isEmpty()) {
			throw Revisar.invalido("Marca lo que vino o lo que ya no se pide");
		}
		for (RecibirPedidoRequest.Linea l : lineas) {
			if (l == null || l.lineaId() == null) {
				throw Revisar.invalido("Marca lo que vino o lo que ya no se pide");
			}
			if (!Revisar.esPresentacion(l.presentacion())) {
				throw Revisar.invalido("Elige si es por unidad o por caja");
			}
			int buenas = Revisar.cantidad(l.buenas(), 0);
			int danadas = Revisar.cantidad(l.danadas(), 0);
			if (buenas + danadas == 0) {
				throw Revisar.invalido("Escribe cuántas vinieron");
			}
			Revisar.costo(l.costoUnitario());
			Revisar.opcional(l.motivoDano(), 120);
		}
		if (cancelar.stream().anyMatch(c -> c == null)) {
			throw Revisar.invalido("Marca lo que vino o lo que ya no se pide");
		}
	}
}
