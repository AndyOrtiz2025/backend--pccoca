package gt.pccoca.backend.clientes.service;

import static gt.pccoca.backend.clientes.service.ReglasCliente.conflicto;
import static gt.pccoca.backend.clientes.service.ReglasCliente.invalido;

import gt.pccoca.backend.clientes.dto.ArchivoClienteResponse;
import gt.pccoca.backend.clientes.dto.ClienteResponse;
import gt.pccoca.backend.clientes.dto.ContrasenaRequest;
import gt.pccoca.backend.clientes.dto.ContrasenaResponse;
import gt.pccoca.backend.clientes.dto.DatoRequest;
import gt.pccoca.backend.clientes.dto.DatoResponse;
import gt.pccoca.backend.clientes.dto.FichaClienteResponse;
import gt.pccoca.backend.clientes.dto.NotaClienteResponse;
import gt.pccoca.backend.clientes.dto.ResumenClienteResponse;
import gt.pccoca.backend.clientes.entity.ClienteFrecuente;
import gt.pccoca.backend.clientes.entity.ContrasenaCliente;
import gt.pccoca.backend.clientes.entity.DatoCliente;
import gt.pccoca.backend.clientes.entity.NotaCliente;
import gt.pccoca.backend.clientes.repository.ClienteFrecuenteRepository;
import gt.pccoca.backend.clientes.repository.ContrasenaClienteRepository;
import gt.pccoca.backend.clientes.repository.DatoClienteRepository;
import gt.pccoca.backend.clientes.repository.NotaClienteRepository;
import gt.pccoca.backend.procesos.entity.Archivo;
import gt.pccoca.backend.procesos.repository.ArchivoRepository;
import gt.pccoca.backend.procesos.service.ReglasProceso;
import gt.pccoca.backend.shared.Textos;
import gt.pccoca.backend.shared.crypto.Cifrador;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.media.MediaStorageService;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import java.text.Collator;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

/**
 * Fichas de los clientes frecuentes de trámites: datos libres, contraseñas cifradas, archivos y
 * notas. Solo Paola (el controlador lo exige). Un cliente desactivado se ve, pero no se cambia.
 */
@Service
public class ClienteService {

	private final ClienteFrecuenteRepository clientes;
	private final DatoClienteRepository datos;
	private final ContrasenaClienteRepository contrasenas;
	private final NotaClienteRepository notas;
	private final ArchivoRepository archivos;
	private final MediaStorageService media;
	private final Cifrador cifrador;
	private final HoraGuatemala hora;

	public ClienteService(ClienteFrecuenteRepository clientes, DatoClienteRepository datos,
			ContrasenaClienteRepository contrasenas, NotaClienteRepository notas, ArchivoRepository archivos,
			MediaStorageService media, Cifrador cifrador, HoraGuatemala hora) {
		this.clientes = clientes;
		this.datos = datos;
		this.contrasenas = contrasenas;
		this.notas = notas;
		this.archivos = archivos;
		this.media = media;
		this.cifrador = cifrador;
		this.hora = hora;
	}

	// ─── Consultas ───

	/** Ordenados por nombre; busca en el nombre y en los datos. */
	@Transactional(readOnly = true)
	public List<ResumenClienteResponse> listar(String consulta) {
		Map<UUID, List<DatoResponse>> datosDe = datos.findAllByOrderByCreatedAtAscIdAsc().stream()
				.collect(Collectors.groupingBy(DatoCliente::getClienteId,
						Collectors.mapping(ClienteService::dato, Collectors.toList())));
		Map<UUID, Long> claves = conteos(clientes.contarContrasenas());
		Map<UUID, Long> papeles = conteos(clientes.contarArchivos());
		Collator orden = Collator.getInstance(Locale.of("es"));
		return clientes.findAll().stream()
				.filter(c -> ReglasCliente.coincide(c.getNombre(),
						datosDe.getOrDefault(c.getId(), List.of()).stream().map(DatoResponse::valor).toList(), consulta))
				.sorted((a, b) -> orden.compare(a.getNombre(), b.getNombre()))
				.map(c -> new ResumenClienteResponse(c.getId(), c.getNombre(), datosDe.getOrDefault(c.getId(), List.of()),
						claves.getOrDefault(c.getId(), 0L), papeles.getOrDefault(c.getId(), 0L), c.isActivo(),
						c.getActualizado()))
				.toList();
	}

	@Transactional(readOnly = true)
	public FichaClienteResponse ficha(UUID id) {
		ClienteFrecuente c = buscar(id);
		List<String> nombresDatos = datos.findAllByOrderByCreatedAtAscIdAsc().stream().map(DatoCliente::getNombre)
				.toList();
		return new FichaClienteResponse(vista(c),
				ReglasCliente.sugerencias(ReglasCliente.DATOS_SUGERIDOS, nombresDatos),
				ReglasCliente.sugerencias(ReglasCliente.SERVICIOS_SUGERIDOS, contrasenas.servicios()));
	}

	// ─── Cliente ───

	@Transactional
	public ClienteResponse crear(String nombre) {
		String limpio = ReglasCliente.nombreCliente(nombre);
		sinRepetir(limpio, null);
		return vista(clientes.save(new ClienteFrecuente(limpio, hora.ahora())));
	}

	@Transactional
	public void renombrar(UUID id, String nombre) {
		String limpio = ReglasCliente.nombreCliente(nombre);
		ClienteFrecuente c = editable(id);
		sinRepetir(limpio, id);
		c.renombrar(limpio, hora.ahora());
	}

	/** Desactivar o reactivar (nunca se borra). */
	@Transactional
	public void activo(UUID id, Boolean activo) {
		if (activo == null) {
			throw invalido("Indica si queda activo");
		}
		buscar(id).activo(activo, hora.ahora());
	}

	// ─── Datos ───

	@Transactional
	public void agregarDato(UUID id, DatoRequest d) {
		DatoRequest limpio = revisarDato(d, hora.hoy());
		ClienteFrecuente c = editable(id);
		if (datos.countByClienteId(id) >= ReglasCliente.MAX_DATOS) {
			throw ReglasCliente.limite(ReglasCliente.MAX_DATOS, "datos");
		}
		datos.save(new DatoCliente(id, limpio.nombre(), limpio.valor()));
		c.tocar(hora.ahora());
	}

	@Transactional
	public void editarDato(UUID id, UUID datoId, DatoRequest d) {
		DatoRequest limpio = revisarDato(d, hora.hoy());
		ClienteFrecuente c = editable(id);
		DatoCliente dato = datos.findByIdAndClienteId(datoId, id)
				.orElseThrow(() -> BusinessException.notFound("Ese dato ya no existe"));
		dato.cambiar(limpio.nombre(), limpio.valor());
		c.tocar(hora.ahora());
	}

	@Transactional
	public void quitarDato(UUID id, UUID datoId) {
		ClienteFrecuente c = editable(id);
		datos.delete(datos.findByIdAndClienteId(datoId, id)
				.orElseThrow(() -> BusinessException.notFound("Ese dato ya no existe")));
		c.tocar(hora.ahora());
	}

	// ─── Contraseñas ───

	@Transactional
	public void agregarContrasena(UUID id, ContrasenaRequest d) {
		String servicio = servicio(d);
		String clave = ReglasCliente.contrasena(d.contrasena());
		ClienteFrecuente c = editable(id);
		if (contrasenas.countByClienteId(id) >= ReglasCliente.MAX_CONTRASENAS) {
			throw ReglasCliente.limite(ReglasCliente.MAX_CONTRASENAS, "contraseñas");
		}
		Instant ahora = hora.ahora();
		contrasenas.save(new ContrasenaCliente(id, servicio, ReglasCliente.opcional(d.usuario(), ReglasCliente.MAX_USUARIO),
				ReglasCliente.opcional(d.nota(), ReglasCliente.MAX_NOTA_CONTRASENA), cifrador.cifrar(clave), ahora));
		c.tocar(ahora);
	}

	/** "Mostrar": la única forma de que una contraseña salga del servidor. */
	@Transactional(readOnly = true)
	public String verContrasena(UUID id, UUID contrasenaId) {
		buscar(id);
		return cifrador.descifrar(contrasena(id, contrasenaId).getContrasenaCifrada());
	}

	/** Si no se escribe una nueva, se queda la que estaba. */
	@Transactional
	public void editarContrasena(UUID id, UUID contrasenaId, ContrasenaRequest d) {
		String servicio = servicio(d);
		boolean nueva = d.contrasena() != null && !d.contrasena().isEmpty();
		String cifrada = nueva ? cifrador.cifrar(ReglasCliente.contrasena(d.contrasena())) : null;
		ClienteFrecuente c = editable(id);
		Instant ahora = hora.ahora();
		contrasena(id, contrasenaId).cambiar(servicio, ReglasCliente.opcional(d.usuario(), ReglasCliente.MAX_USUARIO),
				ReglasCliente.opcional(d.nota(), ReglasCliente.MAX_NOTA_CONTRASENA), cifrada, ahora);
		c.tocar(ahora);
	}

	@Transactional
	public void quitarContrasena(UUID id, UUID contrasenaId) {
		ClienteFrecuente c = editable(id);
		contrasenas.delete(contrasena(id, contrasenaId));
		c.tocar(hora.ahora());
	}

	// ─── Archivos ───

	/** Se quedan hasta que Paola los quite (no se borran solos como los de las entradas). */
	@Transactional
	public List<ArchivoClienteResponse> subirArchivos(UsuarioActual yo, UUID id, List<MultipartFile> lista) {
		if (lista == null || lista.isEmpty()) {
			throw invalido("Elige al menos un archivo");
		}
		ClienteFrecuente c = editable(id);
		if (archivos.countByClienteId(id) + lista.size() > ReglasCliente.MAX_ARCHIVOS) {
			throw ReglasCliente.limite(ReglasCliente.MAX_ARCHIVOS, "archivos");
		}
		Instant ahora = hora.ahora();
		List<ArchivoClienteResponse> subidos = ReglasProceso.preparar(lista).stream().map(a -> {
			Archivo nuevo = archivos.save(Archivo.deCliente(id, a.nombre(), a.tipo(), a.datos().length, ahora, yo.nombre()));
			media.guardar(Archivo.CARPETA_CLIENTES, nuevo.getId(), a.datos());
			return archivo(nuevo);
		}).toList();
		c.tocar(ahora);
		return subidos;
	}

	@Transactional
	public void quitarArchivo(UUID id, UUID archivoId) {
		ClienteFrecuente c = editable(id);
		Archivo a = archivos.findById(archivoId).filter(x -> id.equals(x.getClienteId()))
				.orElseThrow(() -> BusinessException.notFound("Ese archivo ya no existe"));
		archivos.delete(a);
		c.tocar(hora.ahora());
		// Del disco se borra solo si la base confirmó el cambio.
		UUID archivo = a.getId();
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				media.borrar(Archivo.CARPETA_CLIENTES, archivo);
			}
		});
	}

	// ─── Notas ───

	@Transactional
	public void agregarNota(UUID id, String texto) {
		String limpio = ReglasCliente.texto(texto, ReglasCliente.MAX_NOTA, "Escribe la nota");
		ClienteFrecuente c = editable(id);
		Instant ahora = hora.ahora();
		notas.save(new NotaCliente(id, limpio, ahora));
		c.tocar(ahora);
	}

	/** Queda marcada "editada" solo si el texto cambió. */
	@Transactional
	public void editarNota(UUID id, UUID notaId, String texto) {
		String limpio = ReglasCliente.texto(texto, ReglasCliente.MAX_NOTA, "Escribe la nota");
		ClienteFrecuente c = editable(id);
		NotaCliente n = nota(id, notaId);
		if (!n.getTexto().equals(limpio)) {
			Instant ahora = hora.ahora();
			n.editar(limpio, ahora);
			c.tocar(ahora);
		}
	}

	@Transactional
	public void quitarNota(UUID id, UUID notaId) {
		ClienteFrecuente c = editable(id);
		notas.delete(nota(id, notaId));
		c.tocar(hora.ahora());
	}

	// ─── Ayudas ───

	private ClienteFrecuente buscar(UUID id) {
		return clientes.findById(id).orElseThrow(() -> BusinessException.notFound("Ese cliente no existe"));
	}

	/** Un cliente desactivado se puede ver, pero no cambiar hasta reactivarlo. */
	private ClienteFrecuente editable(UUID id) {
		ClienteFrecuente c = buscar(id);
		if (!c.isActivo()) {
			throw conflicto("Reactiva el cliente para hacerle cambios");
		}
		return c;
	}

	private void sinRepetir(String nombre, UUID propio) {
		clientes.findByNombreNormalizado(Textos.normalizar(nombre)).filter(x -> !x.getId().equals(propio))
				.ifPresent(x -> {
					throw conflicto("Ya existe un cliente llamado " + x.getNombre());
				});
	}

	private static DatoRequest revisarDato(DatoRequest d, LocalDate hoy) {
		if (d == null) {
			throw invalido("Escribe qué dato es");
		}
		String nombre = ReglasCliente.texto(d.nombre(), ReglasCliente.MAX_NOMBRE_DATO, "Escribe qué dato es");
		return new DatoRequest(nombre, ReglasCliente.valorDato(nombre, d.valor(), hoy));
	}

	private static String servicio(ContrasenaRequest d) {
		if (d == null) {
			throw invalido("Escribe a qué es la contraseña");
		}
		return ReglasCliente.texto(d.servicio(), ReglasCliente.MAX_SERVICIO, "Escribe a qué es la contraseña");
	}

	private ContrasenaCliente contrasena(UUID id, UUID contrasenaId) {
		return contrasenas.findByIdAndClienteId(contrasenaId, id)
				.orElseThrow(() -> BusinessException.notFound("Esa contraseña ya no existe"));
	}

	private NotaCliente nota(UUID id, UUID notaId) {
		return notas.findByIdAndClienteId(notaId, id)
				.orElseThrow(() -> BusinessException.notFound("Esa nota ya no existe"));
	}

	private static Map<UUID, Long> conteos(List<ClienteFrecuenteRepository.Conteo> lista) {
		return lista.stream().collect(Collectors.toMap(ClienteFrecuenteRepository.Conteo::getId,
				ClienteFrecuenteRepository.Conteo::getTotal));
	}

	private static DatoResponse dato(DatoCliente d) {
		return new DatoResponse(d.getId(), d.getNombre(), d.getValor());
	}

	private static ArchivoClienteResponse archivo(Archivo a) {
		return new ArchivoClienteResponse(a.getId(), a.getNombre(), a.getTipo(), a.getTamano(), a.getSubido());
	}

	private ClienteResponse vista(ClienteFrecuente c) {
		UUID id = c.getId();
		return new ClienteResponse(id, c.getNombre(),
				datos.findByClienteIdOrderByCreatedAtAscIdAsc(id).stream().map(ClienteService::dato).toList(),
				contrasenas.findByClienteIdOrderByCreatedAtAscIdAsc(id).stream()
						.map(p -> new ContrasenaResponse(p.getId(), p.getServicio(), p.getUsuario(), p.getNota(),
								p.getActualizada()))
						.toList(),
				archivos.findByClienteIdOrderBySubidoAsc(id).stream().map(ClienteService::archivo).toList(),
				notas.findByClienteIdOrderByFechaDescIdDesc(id).stream()
						.map(n -> new NotaClienteResponse(n.getId(), n.getTexto(), n.getFecha(), n.getEditada())).toList(),
				c.isActivo(), c.getCreatedAt(), c.getActualizado());
	}
}
