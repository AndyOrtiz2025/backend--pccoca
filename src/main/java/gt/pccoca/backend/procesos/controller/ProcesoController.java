package gt.pccoca.backend.procesos.controller;

import gt.pccoca.backend.procesos.dto.ArchivoResponse;
import gt.pccoca.backend.procesos.dto.EntradaResponse;
import gt.pccoca.backend.procesos.dto.EntradaServicioRequest;
import gt.pccoca.backend.procesos.dto.EntradaTramiteRequest;
import gt.pccoca.backend.procesos.dto.EntregaRequest;
import gt.pccoca.backend.procesos.dto.HistorialResponse;
import gt.pccoca.backend.procesos.dto.ProcesoRequest;
import gt.pccoca.backend.procesos.dto.ProcesoResponse;
import gt.pccoca.backend.procesos.dto.TarjetaSatDto;
import gt.pccoca.backend.procesos.service.EntradaService;
import gt.pccoca.backend.procesos.service.ProcesoService;
import gt.pccoca.backend.shared.security.UsuarioActual;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Entradas y procesos: el mostrador manda y entrega; Paola (trámites) y Oscar (servicios)
 * reciben y trabajan.
 */
@RestController
@RequestMapping("/api/v1")
public class ProcesoController {

	private static final String EMPLEADO = "hasRole('EMPLEADO')";
	private static final String ADMIN = "hasAnyRole('PAOLA', 'OSCAR')";

	private final EntradaService entradas;
	private final ProcesoService procesos;

	public ProcesoController(EntradaService entradas, ProcesoService procesos) {
		this.entradas = entradas;
		this.procesos = procesos;
	}

	// ─── Entradas ───

	/** multipart: "datos" (JSON) + "archivos" (hasta 5, de 5 MB cada uno). */
	@PostMapping(path = "/entradas/tramite", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@PreAuthorize(EMPLEADO)
	public ResponseEntity<EntradaResponse> entradaTramite(@AuthenticationPrincipal UsuarioActual yo,
			@RequestPart("datos") EntradaTramiteRequest datos,
			@RequestPart(name = "archivos", required = false) List<MultipartFile> archivos) {
		return ResponseEntity.status(HttpStatus.CREATED).body(entradas.crearTramite(yo, datos, archivos));
	}

	@PostMapping("/entradas/servicio")
	@PreAuthorize(EMPLEADO)
	public ResponseEntity<EntradaResponse> entradaServicio(@AuthenticationPrincipal UsuarioActual yo,
			@RequestBody EntradaServicioRequest datos) {
		return ResponseEntity.status(HttpStatus.CREATED).body(entradas.crearServicio(yo, datos));
	}

	@GetMapping("/entradas")
	@PreAuthorize(ADMIN)
	public List<EntradaResponse> bandeja(@AuthenticationPrincipal UsuarioActual yo) {
		return entradas.bandeja(yo);
	}

	@PostMapping("/entradas/{id}/leida")
	@PreAuthorize(ADMIN)
	public ResponseEntity<Void> leida(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id) {
		entradas.marcarLeida(yo, id);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/entradas/{id}/descartar")
	@PreAuthorize(ADMIN)
	public ResponseEntity<Void> descartar(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id) {
		entradas.descartar(yo, id);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/entradas/{id}/convertir")
	@PreAuthorize(ADMIN)
	public ResponseEntity<ProcesoResponse> convertir(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id) {
		return ResponseEntity.status(HttpStatus.CREATED).body(entradas.convertir(yo, id));
	}

	// ─── Procesos ───

	@GetMapping("/procesos")
	public List<ProcesoResponse> procesos(@AuthenticationPrincipal UsuarioActual yo) {
		return procesos.listar(yo);
	}

	@PostMapping("/procesos/{id}/estado")
	@PreAuthorize(ADMIN)
	public ProcesoResponse estado(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@RequestBody ProcesoRequest datos) {
		return procesos.cambiarEstado(yo, id, datos.estado());
	}

	@PostMapping("/procesos/{id}/cobro")
	@PreAuthorize(ADMIN)
	public ProcesoResponse cobro(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@RequestBody ProcesoRequest datos) {
		return procesos.definirCobro(yo, id, datos.total(), datos.detalle());
	}

	@PostMapping("/procesos/{id}/notas")
	public ProcesoResponse nota(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@RequestBody ProcesoRequest datos) {
		return procesos.agregarNota(yo, id, datos.texto());
	}

	@PatchMapping("/procesos/{id}/notas/{notaId}")
	public ProcesoResponse editarNota(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@PathVariable UUID notaId, @RequestBody ProcesoRequest datos) {
		return procesos.editarNota(yo, id, notaId, datos.texto());
	}

	@PostMapping("/procesos/{id}/entregar")
	@PreAuthorize(EMPLEADO)
	public ResponseEntity<Void> entregar(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@RequestBody(required = false) EntregaRequest datos) {
		procesos.entregar(yo, id, datos);
		return ResponseEntity.noContent().build();
	}

	@PostMapping(path = "/procesos/{id}/archivos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@PreAuthorize(ADMIN)
	public ResponseEntity<List<ArchivoResponse>> subirArchivos(@AuthenticationPrincipal UsuarioActual yo,
			@PathVariable UUID id, @RequestPart(name = "archivos", required = false) List<MultipartFile> archivos) {
		return ResponseEntity.status(HttpStatus.CREATED).body(procesos.subirArchivos(yo, id, archivos));
	}

	@DeleteMapping("/procesos/{id}/archivos/{archivoId}")
	@PreAuthorize(ADMIN)
	public ResponseEntity<Void> quitarArchivo(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@PathVariable UUID archivoId) {
		procesos.quitarArchivo(yo, id, archivoId);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/procesos/{id}/tarjeta")
	@PreAuthorize("hasRole('PAOLA')")
	public TarjetaSatDto guardarTarjeta(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@RequestBody TarjetaSatDto datos) {
		return procesos.guardarTarjeta(yo, id, datos);
	}

	@DeleteMapping("/procesos/{id}/tarjeta")
	@PreAuthorize("hasRole('PAOLA')")
	public ResponseEntity<Void> borrarTarjeta(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id) {
		procesos.borrarTarjeta(yo, id);
		return ResponseEntity.noContent().build();
	}

	// ─── Archivos e historial ───

	/** Se descarga, nunca se abre dentro de la página. El nombre va en X-Nombre-Archivo. */
	@GetMapping("/archivos/{id}")
	public ResponseEntity<byte[]> archivo(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id) {
		ProcesoService.Descarga d = procesos.archivo(yo, id);
		String nombre = URLEncoder.encode(d.nombre(), StandardCharsets.UTF_8).replace("+", "%20");
		return ResponseEntity.ok()
				.contentType(MediaType.parseMediaType(d.tipo()))
				.header("X-Nombre-Archivo", nombre)
				.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + nombre)
				.header("X-Content-Type-Options", "nosniff")
				.header(HttpHeaders.CACHE_CONTROL, "private, no-store")
				.body(d.datos());
	}

	@GetMapping("/historial")
	@PreAuthorize(ADMIN)
	public HistorialResponse historial(@AuthenticationPrincipal UsuarioActual yo) {
		return procesos.historial(yo);
	}

	@PostMapping("/historial/vaciar")
	@PreAuthorize(ADMIN)
	public Map<String, Integer> vaciar(@AuthenticationPrincipal UsuarioActual yo) {
		return Map.of("quitados", procesos.vaciarHistorial(yo));
	}
}
