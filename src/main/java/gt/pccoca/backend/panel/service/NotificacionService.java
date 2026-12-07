package gt.pccoca.backend.panel.service;

import gt.pccoca.backend.comunicacion.entity.Comentario;
import gt.pccoca.backend.comunicacion.entity.Recordatorio;
import gt.pccoca.backend.comunicacion.repository.ComentarioRepository;
import gt.pccoca.backend.comunicacion.repository.RecordatorioRepository;
import gt.pccoca.backend.comunicacion.service.ReglasRecordatorio;
import gt.pccoca.backend.devoluciones.entity.Devolucion;
import gt.pccoca.backend.devoluciones.entity.EstadoDevuelto;
import gt.pccoca.backend.devoluciones.entity.LineaDevolucion;
import gt.pccoca.backend.devoluciones.repository.DevolucionRepository;
import gt.pccoca.backend.panel.dto.CampanitaResponse;
import gt.pccoca.backend.panel.dto.NotificacionResponse;
import gt.pccoca.backend.panel.service.AvisosStock.Tipo;
import gt.pccoca.backend.procesos.entity.Entrada;
import gt.pccoca.backend.procesos.entity.NotaProceso;
import gt.pccoca.backend.procesos.entity.Proceso;
import gt.pccoca.backend.procesos.repository.EntradaRepository;
import gt.pccoca.backend.procesos.repository.NotaProcesoRepository;
import gt.pccoca.backend.procesos.repository.ProcesoRepository;
import gt.pccoca.backend.productos.entity.Categoria;
import gt.pccoca.backend.productos.entity.Producto;
import gt.pccoca.backend.productos.repository.ProductoRepository;
import gt.pccoca.backend.shared.Textos;
import gt.pccoca.backend.shared.security.Rol;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Notificaciones de la campanita: se calculan de lo que pasa en el sistema (entradas, comentarios,
 * stock, recordatorios…). Solo se guarda qué leyó o eliminó cada usuario. Se limpian solas: las no
 * leídas al mes y las leídas a los 15 días de leerlas.
 */
@Service
public class NotificacionService {

	static final Duration NO_LEIDAS = Duration.ofDays(30);
	static final Duration LEIDAS = Duration.ofDays(15);
	private static final int CAMPANITA = 30;
	private static final int CORTO = 80;

	private final ProductoRepository productos;
	private final ProcesoRepository procesos;
	private final EntradaRepository entradas;
	private final NotaProcesoRepository notas;
	private final ComentarioRepository comentarios;
	private final DevolucionRepository devoluciones;
	private final RecordatorioRepository recordatorios;
	private final AvisosStock avisosStock;
	private final JdbcTemplate jdbc;
	private final HoraGuatemala hora;

	public NotificacionService(ProductoRepository productos, ProcesoRepository procesos, EntradaRepository entradas,
			NotaProcesoRepository notas, ComentarioRepository comentarios, DevolucionRepository devoluciones,
			RecordatorioRepository recordatorios, AvisosStock avisosStock, JdbcTemplate jdbc, HoraGuatemala hora) {
		this.productos = productos;
		this.procesos = procesos;
		this.entradas = entradas;
		this.notas = notas;
		this.comentarios = comentarios;
		this.devoluciones = devoluciones;
		this.recordatorios = recordatorios;
		this.avisosStock = avisosStock;
		this.jdbc = jdbc;
		this.hora = hora;
	}

	/** Un aviso antes de saber si lo leyó. {@code abierto}: ya lo abrió en su pantalla. */
	private record Aviso(String id, String tipo, String titulo, String detalle, Instant fecha, String href,
			boolean abierto) {

		Aviso(String id, String tipo, String titulo, String detalle, Instant fecha, String href) {
			this(id, tipo, titulo, detalle, fecha, href, false);
		}
	}

	private record Estado(Instant leida, Instant eliminada) {
	}

	// ─── Consultas ───

	/** Todos los avisos vigentes de quien entra, los más nuevos primero. */
	@Transactional(readOnly = true)
	public List<NotificacionResponse> todas(UsuarioActual yo) {
		return vigentes(yo, hora.ahora());
	}

	/** La campanita: las 30 más nuevas y cuántas hay sin leer. */
	@Transactional(readOnly = true)
	public CampanitaResponse campanita(UsuarioActual yo) {
		List<NotificacionResponse> todas = vigentes(yo, hora.ahora());
		return new CampanitaResponse(todas.stream().limit(CAMPANITA).toList(),
				(int) todas.stream().filter(n -> !n.leida()).count(), todas.size());
	}

	@Transactional(readOnly = true)
	public int sinLeer(UsuarioActual yo) {
		return (int) vigentes(yo, hora.ahora()).stream().filter(n -> !n.leida()).count();
	}

	// ─── Leídas y eliminadas (cada usuario las suyas) ───

	/** Marca las indicadas, o todas las sin leer. Solo cuenta lo que de verdad es suyo. */
	@Transactional
	public void marcarLeidas(UsuarioActual yo, List<String> ids, boolean todas) {
		Instant ahora = hora.ahora();
		for (String id : propias(yo, ids, todas ? n -> !n.leida() : null, ahora)) {
			jdbc.update("""
					INSERT INTO notificacion_estado (usuario_id, notificacion_id, leida_en) VALUES (?, ?, ?)
					ON CONFLICT (usuario_id, notificacion_id)
					DO UPDATE SET leida_en = COALESCE(notificacion_estado.leida_en, EXCLUDED.leida_en)
					""", yo.id(), id, Timestamp.from(ahora));
		}
	}

	/** Elimina las indicadas, o todas las leídas. Ya no vuelven a salir. */
	@Transactional
	public int eliminar(UsuarioActual yo, List<String> ids, boolean leidas) {
		Instant ahora = hora.ahora();
		List<String> quitar = propias(yo, ids, leidas ? NotificacionResponse::leida : null, ahora);
		for (String id : quitar) {
			jdbc.update("""
					INSERT INTO notificacion_estado (usuario_id, notificacion_id, eliminada_en) VALUES (?, ?, ?)
					ON CONFLICT (usuario_id, notificacion_id) DO UPDATE SET eliminada_en = EXCLUDED.eliminada_en
					""", yo.id(), id, Timestamp.from(ahora));
		}
		return quitar.size();
	}

	/** Cada madrugada: lo que ya no puede volver a salir se olvida. */
	@Scheduled(cron = "0 0 5 * * *", zone = "America/Guatemala")
	@Transactional
	public void limpiar() {
		jdbc.update("DELETE FROM notificacion_estado WHERE COALESCE(eliminada_en, leida_en) < ?",
				Timestamp.from(hora.ahora().minus(NO_LEIDAS).minus(LEIDAS)));
	}

	private List<String> propias(UsuarioActual yo, List<String> ids, Predicate<NotificacionResponse> filtro,
			Instant ahora) {
		List<NotificacionResponse> vigentes = vigentes(yo, ahora);
		if (filtro != null) {
			return vigentes.stream().filter(filtro).map(NotificacionResponse::id).toList();
		}
		Set<String> pedidas = ids == null ? Set.of() : Set.copyOf(ids);
		return vigentes.stream().map(NotificacionResponse::id).filter(pedidas::contains).toList();
	}

	// ─── Cálculo ───

	private List<NotificacionResponse> vigentes(UsuarioActual yo, Instant ahora) {
		Map<String, Estado> estados = new HashMap<>();
		jdbc.query("SELECT notificacion_id, leida_en, eliminada_en FROM notificacion_estado WHERE usuario_id = ?",
				rs -> {
					Timestamp l = rs.getTimestamp("leida_en");
					Timestamp e = rs.getTimestamp("eliminada_en");
					estados.put(rs.getString("notificacion_id"),
							new Estado(l == null ? null : l.toInstant(), e == null ? null : e.toInstant()));
				}, yo.id());
		Instant desdeNoLeidas = ahora.minus(NO_LEIDAS);
		Instant desdeLeidas = ahora.minus(LEIDAS);
		List<NotificacionResponse> salida = new ArrayList<>();
		for (Aviso a : avisos(yo, ahora)) {
			Estado e = estados.get(a.id());
			if (e != null && e.eliminada() != null) {
				continue;
			}
			// Lo que ya abrió en su pantalla (una entrada, un comentario) cuenta como leído desde su fecha.
			Instant leidaEn = e != null && e.leida() != null ? e.leida() : (a.abierto() ? a.fecha() : null);
			boolean vencida = leidaEn != null ? leidaEn.isBefore(desdeLeidas) : a.fecha().isBefore(desdeNoLeidas);
			if (!vencida) {
				salida.add(new NotificacionResponse(a.id(), a.tipo(), a.titulo(), a.detalle(), a.fecha(), a.href(),
						leidaEn != null));
			}
		}
		salida.sort(Comparator.comparing(NotificacionResponse::fecha).reversed());
		return salida;
	}

	private List<Aviso> avisos(UsuarioActual yo, Instant ahora) {
		Instant desde = ahora.minus(NO_LEIDAS).minus(LEIDAS);
		List<Producto> todos = productos.findAll();
		Map<Tipo, Map<UUID, Instant>> stock = avisosStock.vigentes();
		Map<UUID, Producto> porId = todos.stream().collect(Collectors.toMap(Producto::getId, Function.identity()));
		// Un aviso de un producto que ya no existe no se muestra.
		stock.values().forEach(m -> m.keySet().retainAll(porId.keySet()));
		if (yo.rol() == Rol.EMPLEADO) {
			List<Aviso> lista = new ArrayList<>(listos());
			lista.addAll(entendidos(yo, desde));
			lista.addAll(cajas(Rol.EMPLEADO, EnumSet.allOf(Categoria.class), stock, porId));
			return lista;
		}
		Rol rol = yo.rol();
		Set<Categoria> mias = EnumSet.noneOf(Categoria.class);
		for (Categoria c : Categoria.values()) {
			if (c.dueno() == rol) {
				mias.add(c);
			}
		}
		List<Aviso> lista = new ArrayList<>(entradas(rol, desde));
		lista.addAll(comentarios(rol, desde));
		lista.addAll(notasDelMostrador(rol));
		lista.addAll(devoluciones(rol, mias, porId, desde));
		lista.addAll(agotados(rol, mias, stock, porId));
		lista.addAll(cajas(rol, mias, stock, porId));
		lista.addAll(precios(mias, todos, desde));
		lista.addAll(recordatorios(rol, ahora));
		if (rol == Rol.PAOLA) {
			lista.addAll(cuadreMensual(ahora));
		}
		return lista;
	}

	private static String corto(String texto) {
		return texto.length() > CORTO ? texto.substring(0, CORTO) + "…" : texto;
	}

	private static String base(Rol rol) {
		return "/" + rol.valor();
	}

	private static String rutaProductos(Categoria c) {
		return switch (c) {
			case LIBRERIA -> "/paola/productos/libreria";
			case VARIOS -> "/paola/productos/varios";
			case TECNOLOGIA -> "/oscar/tecnologia";
		};
	}

	private List<Aviso> listos() {
		return procesos.findByEstadoOrderByFechaIngresoAsc(Proceso.LISTO).stream().map(p -> {
			String que = p.esTramite() ? p.getTramiteNombre() : p.getEquipo() + " (servicio técnico)";
			Instant fecha = p.getListoDesde() != null ? p.getListoDesde() : p.getFechaIngreso();
			return new Aviso("listo-" + p.getId() + "-" + fecha, "listo", "Listo para entregar: " + p.getClienteNombre(),
					que + " · avisa al cliente", fecha,
					"/empleado/seguimiento/" + (p.esTramite() ? "tramites" : "servicios"));
		}).toList();
	}

	private List<Aviso> entendidos(UsuarioActual yo, Instant desde) {
		return comentarios.findByDeUsuarioIdAndEntendidoGreaterThanEqual(yo.id(), desde).stream()
				.map(c -> new Aviso("entendido-" + c.getId(), "entendido",
						("paola".equals(c.getPara()) ? "Paola" : "Oscar") + " marcó tu comentario como entendido",
						corto(c.getMensaje()), c.getEntendido(), null))
				.toList();
	}

	private List<Aviso> entradas(Rol rol, Instant desde) {
		boolean paola = rol == Rol.PAOLA;
		String tipo = paola ? Entrada.TRAMITE : Entrada.SERVICIO;
		return entradas.findByTipoAndDescartadaFechaIsNullAndFechaGreaterThanEqual(tipo, desde).stream()
				.map(e -> new Aviso("entrada-" + e.getId(), "entrada",
						e.getEnviadaPor() + " envió una entrada: " + e.getClienteNombre(),
						paola ? e.getTramiteNombre() : e.getEquipo() + " · " + e.getFalla(), e.getFecha(),
						base(rol) + (paola ? "/tramites" : "/servicios") + "/entradas", e.isLeida()))
				.toList();
	}

	private List<Aviso> comentarios(Rol rol, Instant desde) {
		return comentarios.findByParaAndFechaGreaterThanEqual(rol.valor(), desde).stream()
				.map((Comentario c) -> new Aviso("comentario-" + c.getId(), "comentario", "Comentario de " + c.getDe(),
						corto(c.getMensaje()), c.getFecha(), base(rol) + "/comentarios", c.getVisto() != null))
				.toList();
	}

	/** Notas que el mostrador dejó en sus trámites o servicios que todavía no se entregan. */
	private List<Aviso> notasDelMostrador(Rol rol) {
		Map<UUID, Proceso> suyos = procesos.findByEstadoNotOrderByFechaIngresoDesc(Proceso.ENTREGADO).stream()
				.filter(p -> p.getResponsable().equals(rol.valor()))
				.collect(Collectors.toMap(Proceso::getId, Function.identity()));
		if (suyos.isEmpty()) {
			return List.of();
		}
		String href = rol == Rol.PAOLA ? "/paola/tramites/en-proceso" : "/oscar/servicios/en-proceso";
		return notas.findByProcesoIdInOrderByFechaAsc(suyos.keySet()).stream().filter(NotaProceso::isDelMostrador)
				.map(n -> new Aviso("nota-" + n.getProcesoId() + "-" + n.getFecha(), "nota",
						n.getAutor() + " dejó una nota: " + suyos.get(n.getProcesoId()).getClienteNombre(),
						corto(n.getTexto()), n.getFecha(), href))
				.toList();
	}

	private List<Aviso> devoluciones(Rol rol, Set<Categoria> mias, Map<UUID, Producto> porId, Instant desde) {
		List<Aviso> lista = new ArrayList<>();
		for (Devolucion d : devoluciones.findByFechaGreaterThanEqualOrderByFechaDesc(desde)) {
			List<LineaDevolucion> suyas = d.getLineas().stream().filter(LineaDevolucion::esDevuelto)
					.filter(l -> l.getProductoId() != null && porId.containsKey(l.getProductoId())
							&& mias.contains(porId.get(l.getProductoId()).getCategoria()))
					.toList();
			if (suyas.isEmpty()) {
				continue;
			}
			boolean defectuoso = suyas.stream().anyMatch(l -> l.getEstado() == EstadoDevuelto.DEFECTUOSO);
			String detalle = suyas.stream().map(l -> l.getCantidad() + " × " + l.getNombre())
					.collect(Collectors.joining(", "))
					+ (defectuoso ? " · defectuoso: se creó un reclamo al proveedor" : "");
			lista.add(new Aviso("devolucion-" + d.getId(), "devolucion", d.getAtendio() + " registró una devolución",
					detalle, d.getFecha(), rol == Rol.PAOLA ? "/paola/devoluciones" : null));
		}
		return lista;
	}

	private static List<Aviso> agotados(Rol rol, Set<Categoria> mias, Map<Tipo, Map<UUID, Instant>> stock,
			Map<UUID, Producto> porId) {
		String href = rol == Rol.PAOLA ? "/paola/pedidos" : "/oscar/tecnologia/inventario";
		return stock.get(Tipo.AGOTADO).entrySet().stream()
				.filter(e -> mias.contains(porId.get(e.getKey()).getCategoria()))
				.map(e -> new Aviso("agotado-" + e.getKey() + "-" + e.getValue(), "agotado",
						"Se agotó: " + porId.get(e.getKey()).getNombre(), "Revisa si hay que pedirlo al proveedor",
						e.getValue(), href))
				.toList();
	}

	/** "Abre cajas de Resistol" / "Ya no hay cajas de Resistol en bodega". El empleado no ve cantidades. */
	private static List<Aviso> cajas(Rol rol, Set<Categoria> categorias, Map<Tipo, Map<UUID, Instant>> stock,
			Map<UUID, Producto> porId) {
		List<Aviso> lista = new ArrayList<>();
		for (Tipo tipo : List.of(Tipo.ABRIR, Tipo.PEDIR)) {
			if (rol == Rol.EMPLEADO && tipo == Tipo.PEDIR) {
				continue;
			}
			for (Map.Entry<UUID, Instant> e : stock.get(tipo).entrySet()) {
				Producto p = porId.get(e.getKey());
				if (!categorias.contains(p.getCategoria())) {
					continue;
				}
				String id = "caja-" + (tipo == Tipo.ABRIR ? "abrir" : "pedir") + ":" + p.getId() + "-" + e.getValue();
				String cajas = Textos.plural(p.nombreDelPaquete()).toLowerCase();
				lista.add(aviso(rol, tipo, id, cajas, p, e.getValue()));
			}
		}
		return lista;
	}

	private static Aviso aviso(Rol rol, Tipo tipo, String id, String cajas, Producto p, Instant fecha) {
		if (rol == Rol.EMPLEADO) {
			return new Aviso(id, "caja", "Abre " + cajas + " de " + p.getNombre(),
					"Se está acabando lo del estante y hay más en bodega", fecha,
					"/empleado/productos/" + p.getCategoria().valor());
		}
		if (tipo == Tipo.ABRIR) {
			return new Aviso(id, "caja", "Abre " + cajas + " de " + p.getNombre(),
					"Quedan " + p.getStockSueltas() + " a la venta y hay " + p.getStockPaquetes() + " en bodega", fecha,
					rutaProductos(p.getCategoria()));
		}
		return new Aviso(id, "caja", "Ya no hay " + cajas + " de " + p.getNombre() + " en bodega",
				"Quedan " + p.getStockSueltas() + " a la venta: hay que pedir al proveedor", fecha,
				rol == Rol.PAOLA ? "/paola/pedidos" : "/oscar/tecnologia/pedidos");
	}

	private static List<Aviso> precios(Set<Categoria> mias, List<Producto> todos, Instant desde) {
		return todos.stream()
				.filter(p -> mias.contains(p.getCategoria()) && p.getPrecioAplicadoFecha() != null
						&& !p.getPrecioAplicadoFecha().isBefore(desde))
				.map(p -> {
					List<String> partes = new ArrayList<>();
					if (p.getPrecioAplicado() != null) {
						partes.add(Formato.q(p.getPrecioAplicado()) + " por unidad");
					}
					if (p.getPrecioAplicadoPaquete() != null) {
						partes.add(Formato.q(p.getPrecioAplicadoPaquete()) + " por "
								+ p.nombreDelPaquete().toLowerCase());
					}
					return new Aviso("precio-" + p.getId() + "-" + p.getPrecioAplicadoFecha(), "precio",
							"Entró el precio nuevo de " + p.getNombre(),
							String.join(" · ", partes) + ": ya se vendieron las de la compra anterior",
							p.getPrecioAplicadoFecha(), rutaProductos(p.getCategoria()));
				})
				.toList();
	}

	/** Un día antes de fin de mes y el último día: le toca el cuadre mensual a Paola. */
	static List<Aviso> cuadreMensual(Instant ahora) {
		LocalDate hoy = HoraGuatemala.diaDe(ahora);
		LocalDate ultimo = YearMonth.from(hoy).atEndOfMonth();
		String mes = YearMonth.from(hoy).toString();
		Instant fecha = HoraGuatemala.inicioDelDia(hoy);
		if (hoy.equals(ultimo.minusDays(1))) {
			return List.of(new Aviso("cuadre-" + mes + "-manana", "recordatorio", "Mañana toca el cuadre mensual",
					"Mañana es el último día del mes: revisa que los cuadres de caja estén al día", fecha,
					"/paola/caja/mes"));
		}
		if (hoy.equals(ultimo)) {
			return List.of(new Aviso("cuadre-" + mes + "-hoy", "recordatorio", "Hoy toca el cuadre mensual",
					"Último día del mes: haz el cuadre de hoy y revisa el resumen del mes", fecha, "/paola/caja/mes"));
		}
		return List.of();
	}

	/** Mientras no lo marque, cada {@code insistirHoras} sale un aviso nuevo sin leer. */
	private List<Aviso> recordatorios(Rol rol, Instant ahora) {
		List<Aviso> lista = new ArrayList<>();
		for (Recordatorio r : recordatorios.findByDueno(rol.valor())) {
			if (!ReglasRecordatorio.toca(r, ahora)) {
				continue;
			}
			Instant desde = ReglasRecordatorio.avisaDesde(r);
			long cada = Duration.ofHours(r.getInsistirHoras()).toMillis();
			long numero = Math.max(0, (ahora.toEpochMilli() - desde.toEpochMilli()) / cada);
			Instant fecha = desde.plusMillis(numero * cada);
			lista.add(new Aviso("recordatorio-" + r.getId() + "-" + r.getVez() + "-" + numero, "recordatorio",
					"Recordatorio: " + r.getTitulo(),
					r.getNota() != null ? r.getNota()
							: ReglasRecordatorio.textoInsistir(r.getInsistirHoras()) + " hasta que lo marques como hecho",
					fecha, base(rol) + "/recordatorios"));
		}
		return lista;
	}
}
