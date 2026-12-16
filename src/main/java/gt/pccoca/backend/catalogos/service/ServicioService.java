package gt.pccoca.backend.catalogos.service;

import static gt.pccoca.backend.catalogos.service.ReglasCatalogo.clave;
import static gt.pccoca.backend.catalogos.service.ReglasCatalogo.conflicto;
import static gt.pccoca.backend.catalogos.service.ReglasCatalogo.invalido;

import gt.pccoca.backend.catalogos.dto.CambioPrecioResponse;
import gt.pccoca.backend.catalogos.dto.ServicioRequest;
import gt.pccoca.backend.catalogos.dto.ServicioResponse;
import gt.pccoca.backend.catalogos.entity.CambioPrecio;
import gt.pccoca.backend.catalogos.entity.Precio;
import gt.pccoca.backend.catalogos.entity.Servicio;
import gt.pccoca.backend.catalogos.repository.CambioPrecioRepository;
import gt.pccoca.backend.catalogos.repository.ServicioRepository;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Catálogo de servicios técnicos: lo administra solo Oscar; el empleado ve los activos; Paola no
 * tiene acceso. Nunca se borra un servicio: se desactiva.
 */
@Service
public class ServicioService {

	/** Íconos que Oscar puede elegir (los mismos del front). */
	static final Set<String> ICONOS = Set.of("wrench", "cctv", "monitor-cog", "app-window", "hard-drive", "key-round",
			"printer", "router", "smartphone", "laptop", "cpu", "shield-check");

	private final ServicioRepository servicios;
	private final CambioPrecioRepository cambios;
	private final HoraGuatemala hora;

	public ServicioService(ServicioRepository servicios, CambioPrecioRepository cambios, HoraGuatemala hora) {
		this.servicios = servicios;
		this.cambios = cambios;
		this.hora = hora;
	}

	@Transactional(readOnly = true)
	public List<ServicioResponse> activos() {
		return ordenados(servicios.findByActivoTrue()).stream().map(s -> ServicioResponse.de(s, null)).toList();
	}

	/** Para Oscar: activos y desactivados, con sus cambios de precio (el más reciente primero). */
	@Transactional(readOnly = true)
	public List<ServicioResponse> todos() {
		Map<UUID, List<CambioPrecioResponse>> porServicio = cambios.findByServicioIdNotNullOrderByFechaDesc().stream()
				.collect(Collectors.groupingBy(CambioPrecio::getServicioId,
						Collectors.mapping(CambioPrecioResponse::de, Collectors.toList())));
		return ordenados(servicios.findAll()).stream()
				.map(s -> ServicioResponse.de(s, porServicio.getOrDefault(s.getId(), List.of())))
				.toList();
	}

	@Transactional
	public ServicioResponse crear(ServicioRequest datos) {
		Servicio s = new Servicio();
		aplicar(s, datos, null);
		// Para que las opciones nuevas ya lleven su id en la respuesta.
		return ServicioResponse.de(servicios.saveAndFlush(s), List.of());
	}

	/** Si el precio cambió, queda quién lo cambió y de cuánto a cuánto. */
	@Transactional
	public ServicioResponse editar(UsuarioActual yo, UUID id, ServicioRequest datos) {
		Servicio s = existente(id);
		Precio antes = s.getPrecio();
		aplicar(s, datos, id);
		if (!antes.igualA(s.getPrecio())) {
			cambios.save(CambioPrecio.deServicio(id, hora.ahora(), yo.nombre(), antes, s.getPrecio()));
		}
		return ServicioResponse.de(servicios.saveAndFlush(s), null);
	}

	@Transactional
	public void cambiarActivo(UUID id, boolean activo) {
		existente(id).setActivo(activo);
	}

	private void aplicar(Servicio s, ServicioRequest d, UUID excepto) {
		if (d == null) {
			throw invalido("Escribe el nombre del servicio");
		}
		String nombre = ReglasCatalogo.texto(d.nombre(), 3, 100, "Escribe el nombre del servicio");
		String descripcion = ReglasCatalogo.opcional(d.descripcion(), 300);
		if (d.icono() == null || !ICONOS.contains(d.icono())) {
			throw invalido("Elige un ícono");
		}
		List<Servicio.Opcion> opciones = new ArrayList<>();
		for (ServicioRequest.Opcion o : d.opciones() == null ? List.<ServicioRequest.Opcion>of() : d.opciones()) {
			if (o == null) {
				throw invalido("Escribe el nombre de la opción");
			}
			opciones.add(new Servicio.Opcion(ReglasCatalogo.texto(o.nombre(), 1, 40, "Escribe el nombre de la opción"),
					ReglasCatalogo.dinero(o.precio(), "el precio de la opción")));
		}
		if (opciones.size() > 10) {
			throw invalido("Máximo 10 opciones");
		}
		if (ReglasCatalogo.hayRepetidos(opciones.stream().map(Servicio.Opcion::nombre).toList())) {
			throw invalido("Hay una opción repetida");
		}
		Precio precio = opciones.isEmpty() ? ReglasCatalogo.precio(d.precio(), d.nota()) : desdeOpciones(opciones, d.nota());
		servicios.findAll().stream()
				.filter(x -> !x.getId().equals(excepto) && clave(x.getNombre()).equals(clave(nombre)))
				.findFirst()
				.ifPresent(x -> {
					throw conflicto("Ya existe el servicio \"" + x.getNombre() + "\"");
				});
		s.datos(nombre, descripcion, d.icono(), precio);
		s.opciones(opciones);
	}

	/** Con opciones, el precio va de la más barata a la más cara. */
	private static Precio desdeOpciones(List<Servicio.Opcion> opciones, String nota) {
		BigDecimal min = opciones.stream().map(Servicio.Opcion::precio).min(Comparator.naturalOrder()).orElseThrow();
		BigDecimal max = opciones.stream().map(Servicio.Opcion::precio).max(Comparator.naturalOrder()).orElseThrow();
		return new Precio(min, max.compareTo(min) > 0 ? max : null, ReglasCatalogo.opcional(nota, 160));
	}

	private Servicio existente(UUID id) {
		return servicios.findById(id).orElseThrow(() -> BusinessException.notFound("Ese servicio ya no existe"));
	}

	private static List<Servicio> ordenados(List<Servicio> lista) {
		return lista.stream().sorted(Comparator.comparing(s -> clave(s.getNombre()))).toList();
	}
}
