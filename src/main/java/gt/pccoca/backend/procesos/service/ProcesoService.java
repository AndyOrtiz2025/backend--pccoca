package gt.pccoca.backend.procesos.service;

import static gt.pccoca.backend.procesos.service.ReglasProceso.conflicto;
import static gt.pccoca.backend.procesos.service.ReglasProceso.invalido;

import gt.pccoca.backend.catalogos.entity.Tramite;
import gt.pccoca.backend.catalogos.repository.TramiteRepository;
import gt.pccoca.backend.pendientes.service.PendienteService;
import gt.pccoca.backend.procesos.dto.ArchivoResponse;
import gt.pccoca.backend.procesos.dto.EntregaRequest;
import gt.pccoca.backend.procesos.dto.HistorialResponse;
import gt.pccoca.backend.procesos.dto.ProcesoResponse;
import gt.pccoca.backend.procesos.dto.TarjetaSatDto;
import gt.pccoca.backend.procesos.entity.Archivo;
import gt.pccoca.backend.procesos.entity.Entrada;
import gt.pccoca.backend.procesos.entity.HistorialVaciado;
import gt.pccoca.backend.procesos.entity.NotaProceso;
import gt.pccoca.backend.procesos.entity.Proceso;
import gt.pccoca.backend.procesos.repository.ArchivoRepository;
import gt.pccoca.backend.procesos.repository.EntradaRepository;
import gt.pccoca.backend.procesos.repository.HistorialVaciadoRepository;
import gt.pccoca.backend.procesos.repository.NotaProcesoRepository;
import gt.pccoca.backend.procesos.repository.ProcesoRepository;
import gt.pccoca.backend.shared.Textos;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.media.MediaStorageService;
import gt.pccoca.backend.shared.money.Dinero;
import gt.pccoca.backend.shared.security.Rol;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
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
import org.springframework.web.multipart.MultipartFile;

/**
 * Trámites de Paola y servicios de Oscar en proceso, con sus estados, cobro, notas con el
 * mostrador, archivos para entregar, tarjeta SAT y entrega. El empleado los ve completos en Seguimiento.
 */
@Service
public class ProcesoService {

	/** Los documentos de los clientes se borran 30 días después de entregar o descartar (decidido por Andy). */
	public static final Duration GUARDAR_DOCUMENTOS = Duration.ofDays(30);
	private static final Set<String> ESTADOS_ADMIN = Set.of("recibido", "en_proceso", "listo");
	private static final Pattern NIT = Pattern.compile("^\\d{1,12}-?[\\dK]$");
	private static final Pattern CORREO = Pattern.compile("^[^\\s@]++@[^\\s@.]++(?:\\.[^\\s@.]++)++$");

	private final ProcesoRepository procesos;
	private final EntradaRepository entradas;
	private final NotaProcesoRepository notas;
	private final ArchivoRepository archivos;
	private final TramiteRepository tramites;
	private final HistorialVaciadoRepository vaciados;
	private final MediaStorageService media;
	private final VistaProceso vista;
	private final HoraGuatemala hora;
	private final PendienteService pendientes;

	public ProcesoService(ProcesoRepository procesos, EntradaRepository entradas, NotaProcesoRepository notas,
			ArchivoRepository archivos, TramiteRepository tramites, HistorialVaciadoRepository vaciados,
			MediaStorageService media, VistaProceso vista, HoraGuatemala hora, PendienteService pendientes) {
		this.procesos = procesos;
		this.entradas = entradas;
		this.notas = notas;
		this.archivos = archivos;
		this.tramites = tramites;
		this.vaciados = vaciados;
		this.media = media;
		this.vista = vista;
		this.hora = hora;
		this.pendientes = pendientes;
	}

	/** Un archivo listo para descargar (clase y no record: lleva un arreglo de bytes). */
	public static final class Descarga {

		private final String nombre;
		private final String tipo;
		private final byte[] datos;

		Descarga(String nombre, String tipo, byte[] datos) {
			this.nombre = nombre;
			this.tipo = tipo;
			this.datos = datos;
		}

		public String nombre() {
			return nombre;
		}

		public String tipo() {
			return tipo;
		}

		public byte[] datos() {
			return datos.clone();
		}
	}

	// ─── Consultas ───

	/** Lo que no se ha entregado: el empleado ve cada uno, Paola sus trámites y Oscar sus servicios. */
	@Transactional(readOnly = true)
	public List<ProcesoResponse> listar(UsuarioActual yo) {
		List<Proceso> activos = procesos.findByEstadoNotOrderByFechaIngresoDesc(Proceso.ENTREGADO);
		if (yo.rol() != Rol.EMPLEADO) {
			String rol = yo.rol().valor();
			activos = activos.stream().filter(p -> p.getResponsable().equals(rol)).toList();
		}
		return vista.procesos(activos, yo);
	}

	/** Lo entregado y lo descartado de Paola u Oscar, hasta que lo vacíen. */
	@Transactional(readOnly = true)
	public HistorialResponse historial(UsuarioActual yo) {
		String tipo = ReglasProceso.tipoDe(yo);
		List<Proceso> entregados = procesos.findByTipoAndEstado(tipo, Proceso.ENTREGADO).stream()
				.filter(p -> p.getArchivado() == null)
				.sorted(Comparator.comparing(Proceso::getEntregaFecha).reversed())
				.toList();
		List<Entrada> descartadas = entradas.findByTipoOrderByFechaDesc(tipo).stream()
				.filter(e -> e.getDescartadaFecha() != null && e.getArchivado() == null)
				.sorted(Comparator.comparing(Entrada::getDescartadaFecha).reversed())
				.toList();
		return new HistorialResponse(vista.procesos(entregados, yo), vista.entradas(descartadas, yo),
				vaciados.findById(yo.rol().valor()).map(HistorialVaciado::getFecha).orElse(null));
	}

	/**
	 * "Vaciar historial": quita de la lista lo entregado y descartado. No se borra: sigue contando
	 * en los reportes.
	 */
	@Transactional
	public int vaciarHistorial(UsuarioActual yo) {
		String tipo = ReglasProceso.tipoDe(yo);
		Instant ahora = hora.ahora();
		int quitados = 0;
		for (Proceso p : procesos.findByTipoAndEstado(tipo, Proceso.ENTREGADO)) {
			if (p.getArchivado() == null) {
				p.archivar(ahora);
				quitados++;
			}
		}
		for (Entrada e : entradas.findByTipoOrderByFechaDesc(tipo)) {
			if (e.getDescartadaFecha() != null && e.getArchivado() == null) {
				e.archivar(ahora);
				quitados++;
			}
		}
		vaciados.findById(yo.rol().valor()).ifPresentOrElse(v -> v.setFecha(ahora),
				() -> vaciados.save(new HistorialVaciado(yo.rol().valor(), ahora)));
		return quitados;
	}

	// ─── Cambios del responsable ───

	/** Recibido → En proceso → Listo para entregar (al estar listo lo ve el mostrador). */
	@Transactional
	public ProcesoResponse cambiarEstado(UsuarioActual yo, UUID id, String nuevo) {
		Proceso p = propio(yo, id);
		if (nuevo == null || !ESTADOS_ADMIN.contains(nuevo) || nuevo.equals(p.getEstado())) {
			throw conflicto("No se puede cambiar a ese estado");
		}
		p.cambiarEstado(nuevo, hora.ahora());
		return vista.proceso(p, yo);
	}

	/** Cuánto cobrar. Se respeta lo que el cliente ya dejó en mostrador. */
	@Transactional
	public ProcesoResponse definirCobro(UsuarioActual yo, UUID id, BigDecimal total, String detalle) {
		BigDecimal t = ReglasProceso.dinero(total, "Escribe cuánto cobrar", "Escribe cuánto cobrar");
		String d = ReglasProceso.opcional(detalle, 80);
		Proceso p = propio(yo, id);
		aplicarCobro(p, t, d == null ? p.getCobroDetalle() : d);
		return vista.proceso(p, yo);
	}

	/**
	 * El cobro con lo acordado en mostrador: cancelado (ya pagó completo), anticipo (se descuenta) o
	 * pendiente. Sin lo del mostrador, se conserva el anticipo que ya tenía.
	 */
	static void aplicarCobro(Proceso p, BigDecimal total, String detalle) {
		String estado = p.getPagoEstado();
		BigDecimal anticipo = p.getPagoAnticipo();
		if (estado == null && p.getCobroAnticipo() != null) {
			estado = "anticipo";
			anticipo = p.getCobroAnticipo();
		}
		if ("cancelado".equals(estado)) {
			p.cobro(total, total, detalle);
		} else if ("anticipo".equals(estado) && anticipo != null) {
			if (anticipo.compareTo(total) > 0) {
				throw invalido("El cliente ya dejó Q " + anticipo.setScale(2).toPlainString()
						+ ": el total no puede ser menor");
			}
			p.cobro(total, anticipo, detalle);
		} else {
			p.cobro(total, null, detalle);
		}
	}

	// ─── Notas (responsable y mostrador) ───

	@Transactional
	public ProcesoResponse agregarNota(UsuarioActual yo, UUID id, String texto) {
		String limpio = textoNota(texto);
		Proceso p = paraNotas(yo, id);
		notas.save(new NotaProceso(p.getId(), hora.ahora(), yo.id(), yo.usuario(), yo.nombre(),
				yo.rol() == Rol.EMPLEADO, limpio));
		return vista.proceso(p, yo);
	}

	/** Cada quien corrige SUS notas; queda marcada como editada. */
	@Transactional
	public ProcesoResponse editarNota(UsuarioActual yo, UUID id, UUID notaId, String texto) {
		String limpio = textoNota(texto);
		Proceso p = paraNotas(yo, id);
		NotaProceso nota = notas.findById(notaId).filter(n -> n.getProcesoId().equals(p.getId()))
				.orElseThrow(() -> BusinessException.notFound("Esa nota ya no existe"));
		if (!nota.getUsuarioId().equals(yo.id())) {
			throw BusinessException.forbidden();
		}
		if (!nota.getTexto().equals(limpio)) {
			nota.editar(limpio, hora.ahora());
		}
		return vista.proceso(p, yo);
	}

	private Proceso paraNotas(UsuarioActual yo, UUID id) {
		if (yo.rol() != Rol.EMPLEADO) {
			return propio(yo, id);
		}
		// El mostrador escribe en cualquiera que no se haya entregado.
		return procesos.findConBloqueo(id).filter(p -> !p.yaEntregado())
				.orElseThrow(() -> conflicto("Ese trámite o servicio ya no está en proceso"));
	}

	private static String textoNota(String texto) {
		String limpio = texto == null ? "" : texto.strip();
		if (limpio.length() < 2) {
			throw invalido("Escribe la nota");
		}
		if (limpio.length() > 300) {
			throw invalido("Máximo 300 caracteres");
		}
		return limpio;
	}

	// ─── Entrega (mostrador) ───

	/** Solo si está "Listo para entregar". Desde ahí sale de Seguimiento. */
	@Transactional
	public void entregar(UsuarioActual yo, UUID id, EntregaRequest d) {
		Proceso p = procesos.findConBloqueo(id)
				.orElseThrow(() -> conflicto("Ese trámite o servicio ya no está en seguimiento"));
		if (!Proceso.LISTO.equals(p.getEstado())) {
			throw conflicto("Solo se puede entregar cuando está Listo para entregar");
		}
		if (d != null && Boolean.TRUE.equals(d.pagaraDespues())) {
			fiar(yo, p, d);
		}
		p.entregar(hora.ahora(), yo.nombre());
	}

	/** Paga una parte (o nada) y lo que falta se carga a su cuenta de Pendientes. */
	private void fiar(UsuarioActual yo, Proceso p, EntregaRequest d) {
		if (p.getCobroTotal() == null) {
			throw conflicto("Todavía no tiene precio: primero hay que decir cuánto cobrar");
		}
		BigDecimal yaDejo = p.getCobroAnticipo() == null ? BigDecimal.ZERO : p.getCobroAnticipo();
		BigDecimal falta = p.getCobroTotal().subtract(yaDejo);
		if (falta.signum() <= 0) {
			throw conflicto("Ya está pagado completo");
		}
		BigDecimal paga = d.pagaAhora() == null ? BigDecimal.ZERO : d.pagaAhora();
		if (paga.signum() < 0 || paga.stripTrailingZeros().scale() > 2) {
			throw invalido("Revisa cuánto paga ahora");
		}
		if (paga.compareTo(falta) >= 0) {
			throw invalido("Si paga todo ahora, elige Pagó todo");
		}
		UUID cuenta = d.cuentaId();
		if (cuenta == null) {
			if (d.nuevaCuenta() == null || d.nuevaCuenta().strip().length() < 2) {
				throw invalido("Elige o escribe el cliente de Pendientes");
			}
			cuenta = pendientes.cuentaParaCliente(d.nuevaCuenta(), d.telefono());
		}
		BigDecimal resto = Dinero.redondear(falta.subtract(paga));
		String que = p.esTramite() ? "Trámite: " + p.getTramiteNombre()
				: "Servicio: " + Textos.limpiar(p.getEquipo() + " " + (p.getMarcaModelo() == null ? "" : p.getMarcaModelo()));
		pendientes.cargoDeProceso(yo, cuenta, que, resto, p.getId());
		p.fiar(resto);
	}

	// ─── Archivos para entregar ───

	@Transactional
	public List<ArchivoResponse> subirArchivos(UsuarioActual yo, UUID id, List<MultipartFile> subidos) {
		Proceso p = propio(yo, id);
		List<MultipartFile> lista = subidos == null ? List.of() : subidos.stream().filter(f -> !f.isEmpty()).toList();
		if (lista.isEmpty()) {
			throw invalido("Elige al menos un archivo");
		}
		if (archivos.countByProcesoId(p.getId()) + lista.size() > ReglasProceso.MAX_ARCHIVOS_ENTREGA) {
			throw conflicto("Máximo 10 archivos por trámite o servicio");
		}
		Instant ahora = hora.ahora();
		List<ArchivoResponse> nuevos = new ArrayList<>();
		for (ReglasProceso.ArchivoListo a : ReglasProceso.preparar(lista)) {
			Archivo archivo = archivos.save(Archivo.paraEntregar(p.getId(), a.nombre(), a.tipo(), a.datos().length,
					ahora, yo.nombre()));
			media.guardar(Archivo.CARPETA_ENTREGAS, archivo.getId(), a.datos());
			nuevos.add(ArchivoResponse.paraEntregar(archivo));
		}
		return nuevos;
	}

	@Transactional
	public void quitarArchivo(UsuarioActual yo, UUID id, UUID archivoId) {
		Proceso p = propio(yo, id);
		Archivo archivo = archivos.findById(archivoId).filter(a -> p.getId().equals(a.getProcesoId()))
				.orElseThrow(() -> BusinessException.notFound("El archivo no existe"));
		archivos.delete(archivo);
		media.borrar(Archivo.CARPETA_ENTREGAS, archivo.getId());
	}

	/**
	 * Descargar. Documentos de entradas: solo Paola (datos personales). Archivos para entregar: su
	 * responsable y el mostrador.
	 */
	@Transactional(readOnly = true)
	public Descarga archivo(UsuarioActual yo, UUID id) {
		Archivo a = archivos.findById(id).orElseThrow(() -> BusinessException.notFound("El archivo no existe"));
		boolean puede;
		if (a.getProcesoId() != null) {
			String responsable = procesos.findById(a.getProcesoId()).map(Proceso::getResponsable).orElse("");
			puede = yo.rol() == Rol.EMPLEADO || responsable.equals(yo.rol().valor());
		} else {
			puede = yo.rol() == Rol.PAOLA;
		}
		if (!puede) {
			throw BusinessException.forbidden();
		}
		if (a.getBorrado() != null) {
			throw BusinessException.notFound("Ese archivo ya se borró: pasaron 30 días desde que se entregó");
		}
		return new Descarga(a.getNombre(), a.getTipo(), media.leer(a.carpeta(), a.getId()));
	}

	// ─── Tarjeta SAT (Paola) ───

	@Transactional
	public TarjetaSatDto guardarTarjeta(UsuarioActual yo, UUID id, TarjetaSatDto d) {
		VistaProceso.DatosTarjeta datos = revisarTarjeta(d);
		Proceso p = propio(yo, id);
		boolean lleva = p.esTramite() && p.getTramiteId() != null
				&& tramites.findById(p.getTramiteId()).map(Tramite::isTarjetaSat).orElse(false);
		if (!lleva) {
			throw conflicto("Este trámite no lleva tarjeta SAT");
		}
		Instant ahora = hora.ahora();
		p.tarjeta(vista.cifrarTarjeta(datos), ahora, yo.nombre());
		return new TarjetaSatDto(datos.nombre(), datos.nit(), datos.contrasenaAgencia(), datos.correo(),
				datos.contrasenaCorreo(), ahora, yo.nombre());
	}

	/** Paola la borra cuando ya no se usa (también después de entregar). */
	@Transactional
	public void borrarTarjeta(UsuarioActual yo, UUID id) {
		if (yo.rol() != Rol.PAOLA) {
			throw BusinessException.forbidden();
		}
		Proceso p = procesos.findConBloqueo(id).filter(Proceso::esTramite)
				.orElseThrow(() -> BusinessException.notFound("Ese trámite ya no existe"));
		p.tarjeta(null, null, null);
	}

	private static VistaProceso.DatosTarjeta revisarTarjeta(TarjetaSatDto d) {
		if (d == null) {
			throw invalido("Escribe el nombre completo");
		}
		String nit = d.nit() == null ? "" : d.nit().strip().toUpperCase(Locale.ROOT);
		if (!NIT.matcher(nit).matches()) {
			throw invalido("Revisa el NIT (números y, al final, un número o K)");
		}
		String correo = d.correo() == null ? "" : d.correo().strip();
		if (!CORREO.matcher(correo).matches()) {
			throw invalido("Revisa el correo");
		}
		if (correo.length() > 60) {
			throw invalido("Máximo 60 caracteres");
		}
		return new VistaProceso.DatosTarjeta(campo(d.nombre(), "el nombre completo", 60), nit,
				campo(d.contrasenaAgencia(), "la contraseña de Agencia Virtual", 40), correo,
				campo(d.contrasenaCorreo(), "la contraseña del correo", 40));
	}

	private static String campo(String valor, String que, int max) {
		String limpio = valor == null ? "" : valor.strip();
		if (limpio.isEmpty()) {
			throw invalido("Escribe " + que);
		}
		if (limpio.length() > max) {
			throw invalido("Máximo " + max + " caracteres");
		}
		return limpio;
	}

	// ─── Borrado de documentos a los 30 días ───

	/**
	 * Borra los documentos (DPI, recibos) y los datos que dictó el cliente de las entradas que se
	 * entregaron o descartaron hace más de 30 días. El expediente queda con el nombre de los
	 * archivos, pero ya no se pueden descargar.
	 */
	@Transactional
	public int borrarDocumentosVencidos() {
		Instant ahora = hora.ahora();
		Instant limite = ahora.minus(GUARDAR_DOCUMENTOS);
		List<Entrada> candidatas = entradas.findByTipoAndDocumentosBorradosIsNull(Entrada.TRAMITE);
		Map<UUID, Proceso> procesoDe = procesos.findAllById(candidatas.stream().map(Entrada::getConvertidaEn)
				.filter(x -> x != null).toList()).stream().collect(Collectors.toMap(Proceso::getId, Function.identity()));
		List<Entrada> vencidas = candidatas.stream().filter(e -> {
			Instant terminada = e.getDescartadaFecha();
			if (terminada == null && e.getConvertidaEn() != null) {
				Proceso p = procesoDe.get(e.getConvertidaEn());
				terminada = p == null ? null : p.getEntregaFecha();
			}
			return terminada != null && terminada.isBefore(limite);
		}).toList();
		if (vencidas.isEmpty()) {
			return 0;
		}
		for (Archivo a : archivos.findByEntradaIdInOrderBySubidoAsc(vencidas.stream().map(Entrada::getId).toList())) {
			if (a.getBorrado() == null) {
				media.borrar(Archivo.CARPETA_ENTRADAS, a.getId());
				a.borrado(ahora);
			}
		}
		vencidas.forEach(e -> e.borrarDocumentos(ahora));
		return vencidas.size();
	}

	// ─── Ayudas ───

	/** Proceso activo que le toca a ese rol (Paola: trámites, Oscar: servicios). */
	private Proceso propio(UsuarioActual yo, UUID id) {
		Proceso p = procesos.findConBloqueo(id).filter(x -> x.getResponsable().equals(yo.rol().valor()))
				.orElseThrow(() -> BusinessException.notFound("Ese trámite o servicio ya no existe"));
		if (p.yaEntregado()) {
			throw conflicto("Ya se entregó al cliente");
		}
		return p;
	}
}
