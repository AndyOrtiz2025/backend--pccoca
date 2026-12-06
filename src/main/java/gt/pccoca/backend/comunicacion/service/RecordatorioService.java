package gt.pccoca.backend.comunicacion.service;

import gt.pccoca.backend.clientes.entity.ClienteFrecuente;
import gt.pccoca.backend.clientes.repository.ClienteFrecuenteRepository;
import gt.pccoca.backend.comunicacion.dto.ListaRecordatoriosResponse;
import gt.pccoca.backend.comunicacion.dto.PosponerRequest;
import gt.pccoca.backend.comunicacion.dto.RecordatorioRequest;
import gt.pccoca.backend.comunicacion.dto.RecordatorioResponse;
import gt.pccoca.backend.comunicacion.dto.RepeticionDto;
import gt.pccoca.backend.comunicacion.entity.Recordatorio;
import gt.pccoca.backend.comunicacion.repository.RecordatorioRepository;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Recordatorios de Paola y Oscar (cada quien los suyos). Cuando toca, avisa (la campanita llega en
 * el PR de notificaciones) y sigue insistiendo hasta que lo marque "Hecho", lo posponga o lo termine.
 */
@Service
public class RecordatorioService {

	private static final Logger LOG = LoggerFactory.getLogger(RecordatorioService.class);
	private static final Set<String> UNIDADES = Set.of(Recordatorio.UNA_VEZ, "dias", "semanas", "meses", "anios");
	private static final Set<Integer> INSISTIR = Set.of(1, 2, 3, 4, 6, 12, 24);
	private static final Pattern FECHA = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");
	private static final Pattern HORA = Pattern.compile("^(?:[01]\\d|2[0-3]):[0-5]\\d$");
	private static final Duration UN_MES = Duration.ofDays(30);
	private static final String ELIGE_FECHA = "Elige la fecha";

	private final RecordatorioRepository recordatorios;
	private final ClienteFrecuenteRepository clientes;
	private final HoraGuatemala hora;

	public RecordatorioService(RecordatorioRepository recordatorios, ClienteFrecuenteRepository clientes,
			HoraGuatemala hora) {
		this.recordatorios = recordatorios;
		this.clientes = clientes;
		this.hora = hora;
	}

	/** Activos (primero los que ya tocan, luego por fecha) y terminados del último mes. */
	@Transactional(readOnly = true)
	public ListaRecordatoriosResponse listar(UsuarioActual yo) {
		Instant ahora = hora.ahora();
		Instant desde = ahora.minus(UN_MES);
		List<Recordatorio> mios = recordatorios.findByDueno(Reglas.dueno(yo)).stream()
				.filter(r -> !r.terminado() || !r.getTerminadoFecha().isBefore(desde)).toList();
		Map<UUID, String> nombres = nombresDeClientes(mios);
		List<RecordatorioResponse> vistas = mios.stream().map(r -> vista(r, ahora, nombres)).toList();
		return new ListaRecordatoriosResponse(
				vistas.stream().filter(v -> v.terminado() == null)
						.sorted(Comparator.comparing(RecordatorioResponse::toca).reversed()
								.thenComparing(RecordatorioResponse::proxima))
						.toList(),
				vistas.stream().filter(v -> v.terminado() != null)
						.sorted(Comparator.comparing((RecordatorioResponse v) -> v.terminado().fecha()).reversed())
						.toList());
	}

	@Transactional
	public RecordatorioResponse crear(UsuarioActual yo, RecordatorioRequest d) {
		String dueno = Reglas.dueno(yo);
		Instant ahora = hora.ahora();
		return vista(recordatorios.save(new Recordatorio(dueno, revisar(dueno, d), ahora)), ahora);
	}

	/** Editar empieza de nuevo desde la fecha elegida. */
	@Transactional
	public RecordatorioResponse editar(UsuarioActual yo, UUID id, RecordatorioRequest d) {
		Recordatorio r = activo(yo, id);
		Recordatorio.Datos datos = revisar(r.getDueno(), d);
		Instant ahora = hora.ahora();
		r.editar(datos, ahora);
		return vista(r, ahora);
	}

	/** "Hecho": solo cuando ya llegó la fecha (no se adelanta a la siguiente vez). */
	@Transactional
	public RecordatorioResponse hecho(UsuarioActual yo, UUID id) {
		Recordatorio r = activo(yo, id);
		Instant ahora = hora.ahora();
		Instant proxima = ReglasRecordatorio.proxima(r);
		if (proxima.isAfter(ahora)) {
			throw Reglas.conflicto("Todavía no llega la fecha (" + ReglasRecordatorio.texto(proxima)
					+ "): no se puede marcar como hecho");
		}
		r.hecho(ReglasRecordatorio.siguienteVez(r, ahora), ahora);
		return vista(r, ahora);
	}

	/** "Recordarme después": en 1 hora, en 3 horas, mañana a las 8:00 a. m. u otra fecha. */
	@Transactional
	public RecordatorioResponse posponer(UsuarioActual yo, UUID id, PosponerRequest d) {
		Recordatorio r = activo(yo, id);
		Instant ahora = hora.ahora();
		Instant hasta = hastaCuando(d, ahora);
		if (!hasta.isAfter(ahora)) {
			throw Reglas.conflicto("Elige una fecha y hora que todavía no haya pasado");
		}
		r.posponer(hasta, ahora);
		return vista(r, ahora);
	}

	@Transactional
	public void terminar(UsuarioActual yo, UUID id) {
		activo(yo, id).terminar("terminado", hora.ahora());
	}

	/** Solo uno terminado (los activos primero se terminan). */
	@Transactional
	public void eliminar(UsuarioActual yo, UUID id) {
		Recordatorio r = buscar(yo, id);
		if (!r.terminado()) {
			throw Reglas.conflicto("Primero termina el recordatorio");
		}
		recordatorios.delete(r);
	}

	/** "Vaciar": quita de una vez todos los terminados. */
	@Transactional
	public int vaciarTerminados(UsuarioActual yo) {
		return recordatorios.borrarTerminados(Reglas.dueno(yo));
	}

	/** Cada madrugada: lo terminado hace más de un mes ya no se guarda. */
	@Scheduled(cron = "0 45 4 * * *", zone = "America/Guatemala")
	@Transactional
	public void borradoDiario() {
		int n = recordatorios.borrarTerminadosAntesDe(hora.ahora().minus(UN_MES));
		if (n > 0) {
			LOG.info("Se borraron {} recordatorios terminados hace más de un mes", n);
		}
	}

	// ─── Ayudas ───

	private Recordatorio buscar(UsuarioActual yo, UUID id) {
		return recordatorios.findByIdAndDueno(id, Reglas.dueno(yo))
				.orElseThrow(() -> BusinessException.notFound("Ese recordatorio no existe"));
	}

	private Recordatorio activo(UsuarioActual yo, UUID id) {
		Recordatorio r = buscar(yo, id);
		if (r.terminado()) {
			throw Reglas.conflicto("Ese recordatorio ya está terminado");
		}
		return r;
	}

	private static Instant hastaCuando(PosponerRequest d, Instant ahora) {
		if (d == null) {
			throw Reglas.invalido("Elige cuándo te recuerdo");
		}
		if (d.opcion() != null) {
			return switch (d.opcion()) {
				case "1h" -> ahora.plus(Duration.ofHours(1));
				case "3h" -> ahora.plus(Duration.ofHours(3));
				case "manana" -> ReglasRecordatorio.mananaALasOcho(ahora);
				default -> throw Reglas.invalido("Elige cuándo te recuerdo");
			};
		}
		return ReglasRecordatorio.enGuatemala(fechaHora(d.fecha(), d.hora()));
	}

	private static LocalDateTime fechaHora(String fecha, String horaTexto) {
		if (fecha == null || !FECHA.matcher(fecha).matches()) {
			throw Reglas.invalido(ELIGE_FECHA);
		}
		if (horaTexto == null || !HORA.matcher(horaTexto).matches()) {
			throw Reglas.invalido("Elige la hora");
		}
		try {
			return LocalDate.parse(fecha).atTime(LocalTime.parse(horaTexto));
		} catch (DateTimeParseException e) {
			throw Reglas.invalido(ELIGE_FECHA);
		}
	}

	private Recordatorio.Datos revisar(String dueno, RecordatorioRequest d) {
		if (d == null) {
			throw Reglas.invalido("Escribe qué te recuerdo (mínimo 3 letras)");
		}
		String titulo = d.titulo() == null ? "" : d.titulo().strip();
		if (titulo.length() < 3) {
			throw Reglas.invalido("Escribe qué te recuerdo (mínimo 3 letras)");
		}
		if (titulo.length() > 100) {
			throw Reglas.invalido("El título es muy largo (máximo 100)");
		}
		String nota = d.nota() == null || d.nota().isBlank() ? null : d.nota().strip();
		if (nota != null && nota.length() > 500) {
			throw Reglas.invalido("La nota es muy larga (máximo 500)");
		}
		LocalDateTime inicio = fechaHora(d.fecha(), d.hora());
		RepeticionDto repetir = d.repetir();
		if (repetir == null || repetir.unidad() == null || !UNIDADES.contains(repetir.unidad())) {
			throw Reglas.invalido("Elige cada cuánto se repite");
		}
		int cada = cada(repetir);
		if (d.insistirHoras() == null || !INSISTIR.contains(d.insistirHoras())) {
			throw Reglas.invalido("Elige cada cuánto");
		}
		return new Recordatorio.Datos(titulo, nota, cliente(dueno, d.clienteId()), inicio, repetir.unidad(), cada,
				d.insistirHoras());
	}

	private static int cada(RepeticionDto repetir) {
		if (Recordatorio.UNA_VEZ.equals(repetir.unidad())) {
			return 1;
		}
		if (repetir.cada() == null) {
			throw Reglas.invalido("Escribe cada cuánto se repite");
		}
		if (repetir.cada() < 1) {
			throw Reglas.invalido("Mínimo cada 1");
		}
		if (repetir.cada() > 365) {
			throw Reglas.invalido("Máximo 365");
		}
		return repetir.cada();
	}

	/** El cliente frecuente es de Paola: solo ella lo liga, y tiene que existir y estar activo. */
	private UUID cliente(String dueno, String clienteId) {
		if (clienteId == null || clienteId.isBlank()) {
			return null;
		}
		if (!"paola".equals(dueno)) {
			throw BusinessException.forbidden();
		}
		UUID id;
		try {
			id = UUID.fromString(clienteId);
		} catch (IllegalArgumentException e) {
			throw Reglas.conflicto("Ese cliente no existe o está desactivado");
		}
		return clientes.findById(id).filter(ClienteFrecuente::isActivo).map(ClienteFrecuente::getId)
				.orElseThrow(() -> Reglas.conflicto("Ese cliente no existe o está desactivado"));
	}

	private Map<UUID, String> nombresDeClientes(List<Recordatorio> lista) {
		List<UUID> ids = lista.stream().map(Recordatorio::getClienteId).filter(Objects::nonNull).distinct().toList();
		return ids.isEmpty() ? Map.of()
				: clientes.findAllById(ids).stream()
						.collect(Collectors.toMap(ClienteFrecuente::getId, ClienteFrecuente::getNombre));
	}

	private RecordatorioResponse vista(Recordatorio r, Instant ahora) {
		return vista(r, ahora, nombresDeClientes(List.of(r)));
	}

	private static RecordatorioResponse vista(Recordatorio r, Instant ahora, Map<UUID, String> nombres) {
		Instant proxima = ReglasRecordatorio.proxima(r);
		RecordatorioResponse.Terminado terminado = r.terminado()
				? new RecordatorioResponse.Terminado(r.getTerminadoFecha(), r.getTerminadoMotivo())
				: null;
		return new RecordatorioResponse(r.getId(), r.getDueno(), r.getTitulo(), r.getNota(), r.getClienteId(),
				r.getInicio().toString(), new RepeticionDto(r.getRepetirUnidad(), r.getRepetirCada()),
				r.getInsistirHoras(), r.getVez(), r.getPospuestoHasta(), terminado, r.getUltimoHecho(), r.getCreatedAt(),
				r.getActualizado(), proxima, !r.terminado() && !proxima.isAfter(ahora), ReglasRecordatorio.toca(r, ahora),
				r.getClienteId() == null ? null : nombres.get(r.getClienteId()));
	}
}
