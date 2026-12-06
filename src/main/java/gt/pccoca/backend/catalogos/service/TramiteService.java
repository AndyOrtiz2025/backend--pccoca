package gt.pccoca.backend.catalogos.service;

import static gt.pccoca.backend.catalogos.service.ReglasCatalogo.clave;
import static gt.pccoca.backend.catalogos.service.ReglasCatalogo.conflicto;
import static gt.pccoca.backend.catalogos.service.ReglasCatalogo.invalido;

import gt.pccoca.backend.catalogos.dto.CambioPrecioResponse;
import gt.pccoca.backend.catalogos.dto.ModuloRequest;
import gt.pccoca.backend.catalogos.dto.ModuloResponse;
import gt.pccoca.backend.catalogos.dto.TramiteRequest;
import gt.pccoca.backend.catalogos.dto.TramiteResponse;
import gt.pccoca.backend.catalogos.entity.CambioPrecio;
import gt.pccoca.backend.catalogos.entity.ModuloTramite;
import gt.pccoca.backend.catalogos.entity.Precio;
import gt.pccoca.backend.catalogos.entity.Tramite;
import gt.pccoca.backend.catalogos.repository.CambioPrecioRepository;
import gt.pccoca.backend.catalogos.repository.ModuloTramiteRepository;
import gt.pccoca.backend.catalogos.repository.TramiteRepository;
import gt.pccoca.backend.shared.Textos;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Catálogo de trámites: lo administra solo Paola; el empleado ve los activos. Nunca se borra un
 * trámite (se desactiva); un módulo solo se elimina vacío.
 */
@Service
public class TramiteService {

	private final ModuloTramiteRepository modulos;
	private final TramiteRepository tramites;
	private final CambioPrecioRepository cambios;
	private final HoraGuatemala hora;

	public TramiteService(ModuloTramiteRepository modulos, TramiteRepository tramites, CambioPrecioRepository cambios,
			HoraGuatemala hora) {
		this.modulos = modulos;
		this.tramites = tramites;
		this.cambios = cambios;
		this.hora = hora;
	}

	// ─── Consultas ───

	@Transactional(readOnly = true)
	public List<ModuloResponse> modulos() {
		return modulos.findAllByOrderByOrdenAsc().stream().map(ModuloResponse::de).toList();
	}

	/** Lo que ve el empleado: solo los activos. */
	@Transactional(readOnly = true)
	public List<TramiteResponse> activos() {
		return ordenados(tramites.findByActivoTrue()).stream().map(t -> TramiteResponse.de(t, null)).toList();
	}

	/** Para Paola: activos e inactivos, con sus cambios de precio (el más reciente primero). */
	@Transactional(readOnly = true)
	public List<TramiteResponse> todos() {
		Map<UUID, List<CambioPrecioResponse>> porTramite = cambios.findByTramiteIdNotNullOrderByFechaDesc().stream()
				.collect(Collectors.groupingBy(CambioPrecio::getTramiteId,
						Collectors.mapping(CambioPrecioResponse::de, Collectors.toList())));
		return ordenados(tramites.findAll()).stream()
				.map(t -> TramiteResponse.de(t, porTramite.getOrDefault(t.getId(), List.of())))
				.toList();
	}

	// ─── Trámites ───

	@Transactional
	public TramiteResponse crear(TramiteRequest datos) {
		Tramite t = new Tramite();
		aplicar(t, datos, null);
		return TramiteResponse.de(tramites.save(t), List.of());
	}

	/** Si el precio cambió, queda quién lo cambió y de cuánto a cuánto. */
	@Transactional
	public TramiteResponse editar(UsuarioActual yo, UUID id, TramiteRequest datos) {
		Tramite t = existente(id);
		Precio antes = t.getPrecio();
		aplicar(t, datos, id);
		if (!antes.igualA(t.getPrecio())) {
			cambios.save(CambioPrecio.deTramite(id, hora.ahora(), yo.nombre(), antes, t.getPrecio()));
		}
		return TramiteResponse.de(t, null);
	}

	/** Desactivar (ya no le sale al empleado; los que están en proceso siguen) o reactivar. */
	@Transactional
	public void cambiarActivo(UUID id, boolean activo) {
		existente(id).setActivo(activo);
	}

	private void aplicar(Tramite t, TramiteRequest d, UUID excepto) {
		if (d == null) {
			throw invalido("Elige el módulo");
		}
		ModuloTramite modulo = modulos.findById(ReglasCatalogo.id(d.moduloId(), conflicto("Ese módulo ya no existe")))
				.orElseThrow(() -> conflicto("Ese módulo ya no existe"));
		String nombre = ReglasCatalogo.texto(d.nombre(), 3, 100, "Escribe el nombre del trámite");
		List<String> requisitos = new ArrayList<>();
		for (String r : d.requisitos() == null ? List.<String>of() : d.requisitos()) {
			String limpio = r == null ? "" : r.strip();
			if (limpio.isEmpty()) {
				throw invalido("Hay un requisito vacío");
			}
			if (limpio.length() > 120) {
				throw invalido("Un requisito tiene más de 120 caracteres");
			}
			requisitos.add(limpio);
		}
		if (requisitos.size() > 20) {
			throw invalido("Máximo 20 requisitos");
		}
		if (ReglasCatalogo.hayRepetidos(requisitos)) {
			throw invalido("Hay un requisito repetido");
		}
		Precio precio = ReglasCatalogo.precio(d.precio(), d.nota());
		tramites.findByModuloId(modulo.getId()).stream()
				.filter(x -> !x.getId().equals(excepto) && clave(x.getNombre()).equals(clave(nombre)))
				.findFirst()
				.ifPresent(x -> {
					throw conflicto("Ya existe \"" + x.getNombre() + "\" en ese módulo");
				});
		t.datos(modulo.getId(), nombre, requisitos, precio, Boolean.TRUE.equals(d.tarjetaSat()));
	}

	private Tramite existente(UUID id) {
		return tramites.findById(id).orElseThrow(() -> BusinessException.notFound("Ese trámite ya no existe"));
	}

	private static List<Tramite> ordenados(List<Tramite> lista) {
		return lista.stream().sorted(Comparator.comparing(t -> clave(t.getNombre()))).toList();
	}

	// ─── Módulos ───

	/** Nuevo módulo: queda como última pestaña. */
	@Transactional
	public ModuloResponse crearModulo(ModuloRequest datos) {
		String nombre = nombreModulo(datos, null);
		int orden = modulos.findAll().stream().mapToInt(ModuloTramite::getOrden).max().orElse(0) + 1;
		return ModuloResponse.de(modulos.save(new ModuloTramite(nombre, orden)));
	}

	/** Cambiar el nombre, o moverlo una posición (se intercambia con el de al lado). */
	@Transactional
	public ModuloResponse editarModulo(UUID id, ModuloRequest datos) {
		ModuloTramite modulo = modulo(id);
		if (datos != null && datos.mover() != null) {
			if (!"izquierda".equals(datos.mover()) && !"derecha".equals(datos.mover())) {
				throw invalido("Elige hacia dónde moverlo");
			}
			List<ModuloTramite> orden = new ArrayList<>(modulos.findAllByOrderByOrdenAsc());
			int i = orden.indexOf(modulo);
			int j = "izquierda".equals(datos.mover()) ? i - 1 : i + 1;
			if (j >= 0 && j < orden.size()) {
				orden.set(i, orden.get(j));
				orden.set(j, modulo);
			}
			for (int k = 0; k < orden.size(); k++) {
				orden.get(k).setOrden(k + 1);
			}
		} else {
			modulo.setNombre(nombreModulo(datos, id));
		}
		return ModuloResponse.de(modulo);
	}

	/** Solo si ya no tiene trámites (ni desactivados); debe quedar al menos uno. */
	@Transactional
	public void eliminarModulo(UUID id) {
		ModuloTramite modulo = modulo(id);
		long n = tramites.countByModuloId(id);
		if (n > 0) {
			throw conflicto("Tiene " + Textos.cantidadCon("trámite", (int) n)
					+ ": pásalos a otro módulo antes de eliminarlo");
		}
		if (modulos.count() == 1) {
			throw conflicto("Debe quedar al menos un módulo");
		}
		modulos.delete(modulo);
	}

	private ModuloTramite modulo(UUID id) {
		return modulos.findById(id).orElseThrow(() -> BusinessException.notFound("Ese módulo ya no existe"));
	}

	private String nombreModulo(ModuloRequest d, UUID excepto) {
		String nombre = ReglasCatalogo.texto(d == null ? null : d.nombre(), 2, 30, "Escribe el nombre del módulo");
		modulos.findAll().stream()
				.filter(m -> !m.getId().equals(excepto) && clave(m.getNombre()).equals(clave(nombre)))
				.findFirst()
				.ifPresent(m -> {
					throw conflicto("Ya existe el módulo \"" + m.getNombre() + "\"");
				});
		return nombre;
	}
}
