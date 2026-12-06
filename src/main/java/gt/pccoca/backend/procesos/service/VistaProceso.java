package gt.pccoca.backend.procesos.service;

import gt.pccoca.backend.catalogos.entity.Tramite;
import gt.pccoca.backend.catalogos.repository.TramiteRepository;
import gt.pccoca.backend.procesos.dto.ArchivoResponse;
import gt.pccoca.backend.procesos.dto.ClienteDto;
import gt.pccoca.backend.procesos.dto.CobroDto;
import gt.pccoca.backend.procesos.dto.EntradaResponse;
import gt.pccoca.backend.procesos.dto.NotaResponse;
import gt.pccoca.backend.procesos.dto.PagoDto;
import gt.pccoca.backend.procesos.dto.ProcesoResponse;
import gt.pccoca.backend.procesos.dto.TarjetaSatDto;
import gt.pccoca.backend.procesos.entity.Archivo;
import gt.pccoca.backend.procesos.entity.Entrada;
import gt.pccoca.backend.procesos.entity.NotaProceso;
import gt.pccoca.backend.procesos.entity.Proceso;
import gt.pccoca.backend.procesos.repository.ArchivoRepository;
import gt.pccoca.backend.procesos.repository.NotaProcesoRepository;
import gt.pccoca.backend.shared.crypto.Cifrador;
import gt.pccoca.backend.shared.security.Rol;
import gt.pccoca.backend.shared.security.UsuarioActual;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Arma lo que ve el front de entradas y procesos, en lote (notas, archivos y catálogo de una sola
 * vez). Los datos cifrados solo se descifran para quien los puede ver.
 */
@Component
public class VistaProceso {

	private final NotaProcesoRepository notas;
	private final ArchivoRepository archivos;
	private final TramiteRepository tramites;
	private final Cifrador cifrador;
	private final JsonMapper json;

	public VistaProceso(NotaProcesoRepository notas, ArchivoRepository archivos, TramiteRepository tramites,
			Cifrador cifrador, JsonMapper json) {
		this.notas = notas;
		this.archivos = archivos;
		this.tramites = tramites;
		this.cifrador = cifrador;
		this.json = json;
	}

	/** Datos de la tarjeta tal como se cifran (sin fecha ni autor, que van en columnas). */
	record DatosTarjeta(String nombre, String nit, String contrasenaAgencia, String correo, String contrasenaCorreo) {
	}

	String cifrarTarjeta(DatosTarjeta t) {
		return cifrador.cifrar(json.writeValueAsString(t));
	}

	public List<EntradaResponse> entradas(List<Entrada> lista, UsuarioActual yo) {
		Map<UUID, List<Archivo>> deEntrada = archivos
				.findByEntradaIdInOrderBySubidoAsc(lista.stream().map(Entrada::getId).toList()).stream()
				.collect(Collectors.groupingBy(Archivo::getEntradaId));
		// Lo que dictó el cliente (correo, NIT, contraseñas): solo Paola.
		boolean verDatos = yo.rol() == Rol.PAOLA;
		return lista.stream().map(e -> entrada(e, deEntrada.getOrDefault(e.getId(), List.of()), verDatos)).toList();
	}

	EntradaResponse entrada(Entrada e, List<Archivo> suyos, boolean verDatos) {
		boolean tramite = Entrada.TRAMITE.equals(e.getTipo());
		return new EntradaResponse(e.getId(), e.getTipo(), new ClienteDto(e.getClienteNombre(), e.getClienteTelefono()),
				e.getNotas(), e.getEnviadaPor(), e.getFecha(), e.isLeida(), e.getConvertidaEn(),
				e.getDescartadaFecha() == null ? null
						: new EntradaResponse.Descartada(e.getDescartadaFecha(), e.getDescartadaPor()),
				e.getArchivado(), e.getTramiteId(), e.getTramiteNombre(),
				tramite ? e.getDocumentos().stream()
						.map(d -> new EntradaResponse.Documento(d.getNombre(), d.isEntregado())).toList() : null,
				tramite ? new PagoDto(e.getPagoEstado(), e.getPagoAnticipo()) : null,
				tramite ? suyos.stream().map(ArchivoResponse::deEntrada).toList() : null,
				verDatos ? cifrador.descifrar(e.getDatosCliente()) : null, e.getServicioId(), e.getServicioNombre(),
				e.getCobroTotal() == null ? null : new CobroDto(e.getCobroTotal(), null, e.getCobroDetalle()),
				e.getEquipo(), e.getMarcaModelo(), e.getFalla(), tramite ? null : List.copyOf(e.getAccesorios()),
				e.getDocumentosBorrados());
	}

	public List<ProcesoResponse> procesos(List<Proceso> lista, UsuarioActual yo) {
		List<UUID> ids = lista.stream().map(Proceso::getId).toList();
		Map<UUID, List<NotaProceso>> notasDe = notas.findByProcesoIdInOrderByFechaAsc(ids).stream()
				.collect(Collectors.groupingBy(NotaProceso::getProcesoId));
		Map<UUID, List<Archivo>> archivosDe = archivos.findByProcesoIdInOrderBySubidoAsc(ids).stream()
				.collect(Collectors.groupingBy(Archivo::getProcesoId));
		Set<UUID> conTarjeta = tramites.findAllById(lista.stream().map(Proceso::getTramiteId)
				.filter(x -> x != null).collect(Collectors.toSet())).stream()
				.filter(Tramite::isTarjetaSat).map(Tramite::getId).collect(Collectors.toSet());
		return lista.stream().map(p -> proceso(p, notasDe.getOrDefault(p.getId(), List.of()),
				archivosDe.getOrDefault(p.getId(), List.of()), conTarjeta.contains(p.getTramiteId()), yo)).toList();
	}

	public ProcesoResponse proceso(Proceso p, UsuarioActual yo) {
		return procesos(List.of(p), yo).getFirst();
	}

	private ProcesoResponse proceso(Proceso p, List<NotaProceso> suyas, List<Archivo> suyos, boolean lleva,
			UsuarioActual yo) {
		boolean tramite = p.esTramite();
		// La tarjeta la llena Paola y la entrega el mostrador; Oscar no ve trámites.
		TarjetaSatDto tarjeta = null;
		if (tramite && p.getTarjetaSat() != null && yo.rol() != Rol.OSCAR) {
			DatosTarjeta t = json.readValue(cifrador.descifrar(p.getTarjetaSat()), DatosTarjeta.class);
			tarjeta = new TarjetaSatDto(t.nombre(), t.nit(), t.contrasenaAgencia(), t.correo(), t.contrasenaCorreo(),
					p.getTarjetaFecha(), p.getTarjetaPor());
		}
		return new ProcesoResponse(p.getId(), p.getTipo(), p.getResponsable(),
				new ClienteDto(p.getClienteNombre(), p.getClienteTelefono()), p.getFechaIngreso(), p.getEstado(),
				p.getListoDesde(), suyas.stream().map(NotaResponse::de).toList(), p.getEntradaId(),
				p.getCobroTotal() == null ? null : new CobroDto(p.getCobroTotal(), p.getCobroAnticipo(), p.getCobroDetalle()),
				p.getPagoEstado() == null ? null : new PagoDto(p.getPagoEstado(), p.getPagoAnticipo()),
				p.getEntregaFecha() == null ? null : new ProcesoResponse.Entrega(p.getEntregaFecha(), p.getEntregadoPor()),
				p.getArchivado(), suyos.stream().map(ArchivoResponse::paraEntregar).toList(), p.getTramiteId(),
				p.getTramiteNombre(), tramite && lleva ? Boolean.TRUE : null, tarjeta, p.getEquipo(), p.getMarcaModelo(),
				p.getFalla(), tramite ? null : List.copyOf(p.getAccesorios()));
	}
}
