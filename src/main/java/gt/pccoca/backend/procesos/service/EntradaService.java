package gt.pccoca.backend.procesos.service;

import static gt.pccoca.backend.procesos.service.ReglasProceso.conflicto;
import static gt.pccoca.backend.procesos.service.ReglasProceso.invalido;

import gt.pccoca.backend.catalogos.entity.OpcionServicio;
import gt.pccoca.backend.catalogos.entity.Precio;
import gt.pccoca.backend.catalogos.entity.Servicio;
import gt.pccoca.backend.catalogos.entity.Tramite;
import gt.pccoca.backend.catalogos.repository.ModuloTramiteRepository;
import gt.pccoca.backend.catalogos.repository.ServicioRepository;
import gt.pccoca.backend.catalogos.repository.TramiteRepository;
import gt.pccoca.backend.procesos.dto.ClienteDto;
import gt.pccoca.backend.procesos.dto.EntradaResponse;
import gt.pccoca.backend.procesos.dto.EntradaServicioRequest;
import gt.pccoca.backend.procesos.dto.EntradaTramiteRequest;
import gt.pccoca.backend.procesos.dto.ProcesoResponse;
import gt.pccoca.backend.procesos.entity.Archivo;
import gt.pccoca.backend.procesos.entity.Documento;
import gt.pccoca.backend.procesos.entity.Entrada;
import gt.pccoca.backend.procesos.entity.NotaProceso;
import gt.pccoca.backend.procesos.entity.Proceso;
import gt.pccoca.backend.procesos.repository.ArchivoRepository;
import gt.pccoca.backend.procesos.repository.EntradaRepository;
import gt.pccoca.backend.procesos.repository.NotaProcesoRepository;
import gt.pccoca.backend.procesos.repository.ProcesoRepository;
import gt.pccoca.backend.shared.crypto.Cifrador;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.media.MediaStorageService;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import gt.pccoca.backend.usuarios.entity.Usuario;
import gt.pccoca.backend.usuarios.repository.UsuarioRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Entradas (secciones 8.9 y 8.10): el mostrador manda a Paola los trámites y a Oscar los
 * servicios técnicos. El nombre y el precio salen del catálogo del servidor, nunca del navegador.
 */
@Service
public class EntradaService {

	static final Set<String> EQUIPOS = Set.of("Laptop", "PC", "Celular", "Impresora", "Cámara", "Otro");

	private final EntradaRepository entradas;
	private final ProcesoRepository procesos;
	private final NotaProcesoRepository notas;
	private final ArchivoRepository archivos;
	private final TramiteRepository tramites;
	private final ModuloTramiteRepository modulos;
	private final ServicioRepository servicios;
	private final UsuarioRepository usuarios;
	private final MediaStorageService media;
	private final Cifrador cifrador;
	private final VistaProceso vista;
	private final HoraGuatemala hora;

	public EntradaService(EntradaRepository entradas, ProcesoRepository procesos, NotaProcesoRepository notas,
			ArchivoRepository archivos, TramiteRepository tramites, ModuloTramiteRepository modulos,
			ServicioRepository servicios, UsuarioRepository usuarios, MediaStorageService media, Cifrador cifrador,
			VistaProceso vista, HoraGuatemala hora) {
		this.entradas = entradas;
		this.procesos = procesos;
		this.notas = notas;
		this.archivos = archivos;
		this.tramites = tramites;
		this.modulos = modulos;
		this.servicios = servicios;
		this.usuarios = usuarios;
		this.media = media;
		this.cifrador = cifrador;
		this.vista = vista;
		this.hora = hora;
	}

	// ─── Enviar (mostrador) ───

	@Transactional
	public EntradaResponse crearTramite(UsuarioActual yo, EntradaTramiteRequest d, List<MultipartFile> subidos) {
		if (d == null) {
			throw invalido("Escribe el nombre del cliente");
		}
		ClienteDto cliente = ReglasProceso.cliente(d.cliente());
		if (d.tramiteId() == null || d.tramiteId().isBlank()) {
			throw invalido("Elige el tipo de trámite");
		}
		String estado = d.pago() == null ? null : d.pago().estado();
		if (!Set.of("cancelado", "pendiente", "anticipo").contains(estado == null ? "" : estado)) {
			throw invalido("Indica si el cliente pagó");
		}
		BigDecimal anticipo = "anticipo".equals(estado) ? ReglasProceso.dinero(d.pago().anticipo(),
				"Escribe el monto del anticipo", "El anticipo debe ser mayor a Q 0.00") : null;
		String datosCliente = ReglasProceso.opcional(d.datosCliente(), 1000);
		String notasTexto = ReglasProceso.opcional(d.notas(), 500);
		List<MultipartFile> lista = subidos == null ? List.of() : subidos.stream().filter(f -> !f.isEmpty()).toList();
		if (lista.size() > ReglasProceso.MAX_ARCHIVOS_ENTRADA) {
			throw invalido("Máximo 5 archivos por entrada");
		}

		Tramite tramite = tramites.findById(uuid(d.tramiteId())).filter(Tramite::isActivo)
				.orElseThrow(() -> conflicto("Ese trámite ya no está en el catálogo"));
		// Si el anticipo cubre el precio completo, en realidad el pago está cancelado.
		Precio precio = tramite.getPrecio();
		BigDecimal tope = precio.getMontoMax() != null ? precio.getMontoMax() : precio.getMonto();
		if (anticipo != null && tope != null && anticipo.compareTo(tope) >= 0) {
			throw conflicto("El anticipo cubre todo el precio: marca el pago como Cancelado");
		}
		List<ReglasProceso.ArchivoListo> listos = ReglasProceso.preparar(lista);

		String modulo = modulos.findById(tramite.getModuloId()).map(m -> m.getNombre()).orElse("Otros");
		// Solo cuentan los requisitos que el trámite realmente pide.
		List<EntradaTramiteRequest.DocumentoDto> marcados = d.documentos() == null ? List.of() : d.documentos();
		List<Documento> documentos = tramite.getRequisitos().stream()
				.map(r -> new Documento(r, marcados.stream()
						.anyMatch(x -> x != null && r.equals(x.nombre()) && Boolean.TRUE.equals(x.entregado()))))
				.toList();
		Instant ahora = hora.ahora();
		Entrada e = entradas.save(Entrada.deTramite(base(yo, cliente, notasTexto, ahora), tramite.getId(),
				modulo + " · " + tramite.getNombre(), estado, anticipo, cifrador.cifrar(datosCliente), documentos));
		List<Archivo> guardados = new ArrayList<>();
		for (ReglasProceso.ArchivoListo a : listos) {
			Archivo archivo = archivos.save(Archivo.deEntrada(e.getId(), a.nombre(), a.tipo(), a.datos().length, ahora,
					yo.nombre()));
			media.guardar(Archivo.CARPETA_ENTRADAS, archivo.getId(), a.datos());
			guardados.add(archivo);
		}
		return vista.entrada(e, guardados, false);
	}

	@Transactional
	public EntradaResponse crearServicio(UsuarioActual yo, EntradaServicioRequest d) {
		if (d == null) {
			throw invalido("Escribe el nombre del cliente");
		}
		ClienteDto cliente = ReglasProceso.cliente(d.cliente());
		if (d.equipo() == null || !EQUIPOS.contains(d.equipo())) {
			throw invalido("Elige el tipo de equipo");
		}
		String marcaModelo = ReglasProceso.opcional(d.marcaModelo(), 80);
		String falla = d.falla() == null ? "" : d.falla().strip();
		if (falla.length() < 3) {
			throw invalido("Describe la falla reportada");
		}
		if (falla.length() > 500) {
			throw invalido("Máximo 500 caracteres");
		}
		List<String> accesorios = accesorios(d.accesorios());
		String notasTexto = ReglasProceso.opcional(d.notas(), 500);
		CobroServicio cobro = cobroServicio(d.servicioId(), d.opcionId());
		Servicio servicio = cobro.servicio();
		Entrada.ServicioElegido elegido = new Entrada.ServicioElegido(servicio == null ? null : servicio.getId(),
				servicio == null ? null : servicio.getNombre(), cobro.total(), cobro.detalle());
		Entrada e = entradas.save(Entrada.deServicio(base(yo, cliente, notasTexto, hora.ahora()), elegido,
				new Entrada.Equipo(d.equipo(), marcaModelo, falla, accesorios)));
		return vista.entrada(e, List.of(), false);
	}

	private static List<String> accesorios(List<String> lista) {
		List<String> accesorios = (lista == null ? List.<String>of() : lista).stream()
				.filter(a -> a != null && !a.isBlank()).map(String::strip).toList();
		if (accesorios.size() > 10) {
			throw invalido("Máximo 10 accesorios");
		}
		if (accesorios.stream().anyMatch(a -> a.length() > 100)) {
			throw invalido("Máximo 100 caracteres");
		}
		return accesorios;
	}

	/** El servicio elegido y su precio fijo, si lo tiene (total y detalle quedan null si no). */
	private record CobroServicio(Servicio servicio, BigDecimal total, String detalle) {
	}

	/** El precio sale del catálogo: el navegador solo manda qué servicio y qué opción. */
	private CobroServicio cobroServicio(String servicioId, String opcionId) {
		boolean conOpcion = opcionId != null && !opcionId.isBlank();
		if (servicioId == null || servicioId.isBlank()) {
			if (conOpcion) {
				throw conflicto("Elige primero el servicio");
			}
			return new CobroServicio(null, null, null);
		}
		Servicio servicio = servicios.findById(uuid(servicioId)).filter(Servicio::isActivo)
				.orElseThrow(() -> conflicto("Ese servicio ya no se ofrece"));
		if (!servicio.getOpciones().isEmpty()) {
			OpcionServicio opcion = servicio.getOpciones().stream()
					.filter(o -> o.getId().toString().equals(opcionId)).findFirst()
					.orElseThrow(() -> conflicto("Elige una opción de \"" + servicio.getNombre() + "\""));
			return new CobroServicio(servicio, opcion.getPrecio(), servicio.getNombre() + " · " + opcion.getNombre());
		}
		if (conOpcion) {
			throw conflicto("\"" + servicio.getNombre() + "\" no tiene opciones");
		}
		Precio precio = servicio.getPrecio();
		if (precio.getMonto() != null && precio.getMontoMax() == null) {
			return new CobroServicio(servicio, precio.getMonto(), servicio.getNombre());
		}
		return new CobroServicio(servicio, null, null);
	}

	// ─── Bandeja (Paola: trámites, Oscar: servicios) ───

	/** Solo las que faltan por atender, la más reciente primero. */
	@Transactional(readOnly = true)
	public List<EntradaResponse> bandeja(UsuarioActual yo) {
		return vista.entradas(entradas.findByTipoOrderByFechaDesc(ReglasProceso.tipoDe(yo)).stream()
				.filter(Entrada::pendiente).toList(), yo);
	}

	/** Al abrirla deja de contar como "no leída". */
	@Transactional
	public void marcarLeida(UsuarioActual yo, UUID id) {
		pendiente(yo, id).marcarLeida();
	}

	/** Llegó repetida o el cliente ya no quiso. No se borra: pasa al historial. */
	@Transactional
	public void descartar(UsuarioActual yo, UUID id) {
		pendiente(yo, id).descartar(hora.ahora(), yo.nombre());
	}

	/**
	 * "Pasar a En proceso": crea el expediente. Trámite: con el precio fijo del catálogo y lo que
	 * se acordó en mostrador. Servicio: con el cobro que se calculó al recibirla (si tenía).
	 */
	@Transactional
	public ProcesoResponse convertir(UsuarioActual yo, UUID id) {
		Entrada e = pendiente(yo, id);
		Proceso p = new Proceso(e);
		if (p.esTramite()) {
			tramites.findById(e.getTramiteId())
					.map(Tramite::getPrecio)
					.filter(pr -> pr.getMonto() != null && pr.getMontoMax() == null)
					.ifPresent(pr -> ProcesoService.aplicarCobro(p, pr.getMonto(), null));
		} else if (e.getCobroTotal() != null) {
			p.cobro(e.getCobroTotal(), null, e.getCobroDetalle());
		}
		procesos.save(p);
		if (e.getNotas() != null) {
			// La nota que escribió el mostrador al mandarla queda como la primera de la conversación.
			String usuario = usuarios.findById(e.usuarioId()).map(Usuario::getUsuario).orElse("");
			notas.save(new NotaProceso(p.getId(), e.getFecha(), e.usuarioId(), usuario, e.getEnviadaPor(), true,
					e.getNotas()));
		}
		e.convertidaEn(p.getId());
		return vista.proceso(p, yo);
	}

	private Entrada pendiente(UsuarioActual yo, UUID id) {
		Entrada e = entradas.findConBloqueo(id).filter(x -> x.getTipo().equals(ReglasProceso.tipoDe(yo)))
				.orElseThrow(() -> BusinessException.notFound("Esa entrada ya no existe"));
		if (e.getConvertidaEn() != null) {
			throw conflicto("Esa entrada ya está En proceso");
		}
		if (e.getDescartadaFecha() != null) {
			throw conflicto("Esa entrada ya se descartó");
		}
		return e;
	}

	private static Entrada.Base base(UsuarioActual yo, ClienteDto c, String notas, Instant ahora) {
		return new Entrada.Base(ahora, yo.id(), yo.nombre(), c.nombre(), c.telefono(), notas);
	}

	private static UUID uuid(String texto) {
		try {
			return UUID.fromString(texto);
		} catch (IllegalArgumentException e) {
			return new UUID(0, 0);
		}
	}
}
