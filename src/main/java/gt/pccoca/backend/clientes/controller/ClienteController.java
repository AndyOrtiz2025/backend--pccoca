package gt.pccoca.backend.clientes.controller;

import gt.pccoca.backend.clientes.dto.ActivoRequest;
import gt.pccoca.backend.clientes.dto.ArchivoClienteResponse;
import gt.pccoca.backend.clientes.dto.ClienteRequest;
import gt.pccoca.backend.clientes.dto.ClienteResponse;
import gt.pccoca.backend.clientes.dto.ContrasenaRequest;
import gt.pccoca.backend.clientes.dto.ContrasenaVerResponse;
import gt.pccoca.backend.clientes.dto.DatoRequest;
import gt.pccoca.backend.clientes.dto.FichaClienteResponse;
import gt.pccoca.backend.clientes.dto.NotaRequest;
import gt.pccoca.backend.clientes.dto.ResumenClienteResponse;
import gt.pccoca.backend.clientes.service.ClienteService;
import gt.pccoca.backend.shared.security.UsuarioActual;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Clientes frecuentes de trámites: son datos personales y contraseñas, así que solo Paola. */
@RestController
@RequestMapping("/api/v1/clientes")
@PreAuthorize("hasRole('PAOLA')")
public class ClienteController {

	private static final String DATO = "/{id}/datos/{datoId}";
	private static final String CONTRASENA = "/{id}/contrasenas/{contrasenaId}";
	private static final String NOTA = "/{id}/notas/{notaId}";

	private final ClienteService clientes;

	public ClienteController(ClienteService clientes) {
		this.clientes = clientes;
	}

	@GetMapping
	public List<ResumenClienteResponse> listar(@RequestParam(name = "q", required = false) String consulta) {
		return clientes.listar(consulta);
	}

	@GetMapping("/{id}")
	public FichaClienteResponse ficha(@PathVariable UUID id) {
		return clientes.ficha(id);
	}

	@PostMapping
	public ResponseEntity<ClienteResponse> crear(@RequestBody ClienteRequest datos) {
		return ResponseEntity.status(HttpStatus.CREATED).body(clientes.crear(datos.nombre()));
	}

	@PatchMapping("/{id}")
	public ResponseEntity<Void> renombrar(@PathVariable UUID id, @RequestBody ClienteRequest datos) {
		clientes.renombrar(id, datos.nombre());
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/{id}/activo")
	public ResponseEntity<Void> activo(@PathVariable UUID id, @RequestBody ActivoRequest datos) {
		clientes.activo(id, datos.activo());
		return ResponseEntity.noContent().build();
	}

	// ─── Datos ───

	@PostMapping("/{id}/datos")
	public ResponseEntity<Void> agregarDato(@PathVariable UUID id, @RequestBody DatoRequest datos) {
		clientes.agregarDato(id, datos);
		return ResponseEntity.status(HttpStatus.CREATED).build();
	}

	@PatchMapping(DATO)
	public ResponseEntity<Void> editarDato(@PathVariable UUID id, @PathVariable UUID datoId,
			@RequestBody DatoRequest datos) {
		clientes.editarDato(id, datoId, datos);
		return ResponseEntity.noContent().build();
	}

	@DeleteMapping(DATO)
	public ResponseEntity<Void> quitarDato(@PathVariable UUID id, @PathVariable UUID datoId) {
		clientes.quitarDato(id, datoId);
		return ResponseEntity.noContent().build();
	}

	// ─── Contraseñas ───

	@PostMapping("/{id}/contrasenas")
	public ResponseEntity<Void> agregarContrasena(@PathVariable UUID id, @RequestBody ContrasenaRequest datos) {
		clientes.agregarContrasena(id, datos);
		return ResponseEntity.status(HttpStatus.CREATED).build();
	}

	/** "Mostrar": nunca se guarda en caché. */
	@GetMapping(CONTRASENA)
	public ResponseEntity<ContrasenaVerResponse> verContrasena(@PathVariable UUID id,
			@PathVariable UUID contrasenaId) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate())
				.body(new ContrasenaVerResponse(clientes.verContrasena(id, contrasenaId)));
	}

	@PatchMapping(CONTRASENA)
	public ResponseEntity<Void> editarContrasena(@PathVariable UUID id, @PathVariable UUID contrasenaId,
			@RequestBody ContrasenaRequest datos) {
		clientes.editarContrasena(id, contrasenaId, datos);
		return ResponseEntity.noContent().build();
	}

	@DeleteMapping(CONTRASENA)
	public ResponseEntity<Void> quitarContrasena(@PathVariable UUID id, @PathVariable UUID contrasenaId) {
		clientes.quitarContrasena(id, contrasenaId);
		return ResponseEntity.noContent().build();
	}

	// ─── Archivos (se descargan por /api/v1/archivos/{id}) ───

	@PostMapping(path = "/{id}/archivos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<List<ArchivoClienteResponse>> subirArchivos(@AuthenticationPrincipal UsuarioActual yo,
			@PathVariable UUID id, @RequestPart(name = "archivos", required = false) List<MultipartFile> archivos) {
		return ResponseEntity.status(HttpStatus.CREATED).body(clientes.subirArchivos(yo, id, archivos));
	}

	@DeleteMapping("/{id}/archivos/{archivoId}")
	public ResponseEntity<Void> quitarArchivo(@PathVariable UUID id, @PathVariable UUID archivoId) {
		clientes.quitarArchivo(id, archivoId);
		return ResponseEntity.noContent().build();
	}

	// ─── Notas ───

	@PostMapping("/{id}/notas")
	public ResponseEntity<Void> agregarNota(@PathVariable UUID id, @RequestBody NotaRequest datos) {
		clientes.agregarNota(id, datos.texto());
		return ResponseEntity.status(HttpStatus.CREATED).build();
	}

	@PatchMapping(NOTA)
	public ResponseEntity<Void> editarNota(@PathVariable UUID id, @PathVariable UUID notaId,
			@RequestBody NotaRequest datos) {
		clientes.editarNota(id, notaId, datos.texto());
		return ResponseEntity.noContent().build();
	}

	@DeleteMapping(NOTA)
	public ResponseEntity<Void> quitarNota(@PathVariable UUID id, @PathVariable UUID notaId) {
		clientes.quitarNota(id, notaId);
		return ResponseEntity.noContent().build();
	}
}
