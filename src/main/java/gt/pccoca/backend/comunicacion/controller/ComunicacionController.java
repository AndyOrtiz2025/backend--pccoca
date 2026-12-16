package gt.pccoca.backend.comunicacion.controller;

import gt.pccoca.backend.comunicacion.dto.ComentarioEnviadoResponse;
import gt.pccoca.backend.comunicacion.dto.ComentarioRequest;
import gt.pccoca.backend.comunicacion.dto.ComentarioResponse;
import gt.pccoca.backend.comunicacion.dto.NotaPersonalRequest;
import gt.pccoca.backend.comunicacion.dto.NotaPersonalResponse;
import gt.pccoca.backend.comunicacion.service.ComentarioService;
import gt.pccoca.backend.comunicacion.service.NotaPersonalService;
import gt.pccoca.backend.shared.security.UsuarioActual;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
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
import org.springframework.web.bind.annotation.RestController;

/** Comentarios del empleado para Paola u Oscar y el block de notas de cada uno. */
@RestController
@RequestMapping("/api/v1")
public class ComunicacionController {

	private static final String EMPLEADO = "hasRole('EMPLEADO')";
	private static final String ADMIN = "hasAnyRole('PAOLA', 'OSCAR')";

	private final ComentarioService comentarios;
	private final NotaPersonalService notas;

	public ComunicacionController(ComentarioService comentarios, NotaPersonalService notas) {
		this.comentarios = comentarios;
		this.notas = notas;
	}

	// ─── Comentarios ───

	@PostMapping("/comentarios")
	@PreAuthorize(EMPLEADO)
	public ResponseEntity<ComentarioResponse> enviar(@AuthenticationPrincipal UsuarioActual yo,
			@RequestBody ComentarioRequest datos) {
		return ResponseEntity.status(HttpStatus.CREATED).body(comentarios.enviar(yo, datos));
	}

	@GetMapping("/comentarios/enviados")
	@PreAuthorize(EMPLEADO)
	public List<ComentarioEnviadoResponse> enviados(@AuthenticationPrincipal UsuarioActual yo) {
		return comentarios.enviados(yo);
	}

	@GetMapping("/comentarios")
	@PreAuthorize(ADMIN)
	public List<ComentarioResponse> bandeja(@AuthenticationPrincipal UsuarioActual yo) {
		return comentarios.bandeja(yo);
	}

	@PostMapping("/comentarios/vistos")
	@PreAuthorize(ADMIN)
	public Map<String, Integer> vistos(@AuthenticationPrincipal UsuarioActual yo) {
		return Map.of("marcados", comentarios.marcarVistos(yo));
	}

	@PostMapping("/comentarios/{id}/entendido")
	@PreAuthorize(ADMIN)
	public ResponseEntity<Void> entendido(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id) {
		comentarios.entendido(yo, id);
		return ResponseEntity.noContent().build();
	}

	// ─── Block de notas ───

	@GetMapping("/notas")
	@PreAuthorize(ADMIN)
	public List<NotaPersonalResponse> notas(@AuthenticationPrincipal UsuarioActual yo,
			@RequestParam(name = "q", required = false) String consulta) {
		return notas.listar(yo, consulta);
	}

	@PostMapping("/notas")
	@PreAuthorize(ADMIN)
	public ResponseEntity<NotaPersonalResponse> crearNota(@AuthenticationPrincipal UsuarioActual yo,
			@RequestBody NotaPersonalRequest datos) {
		return ResponseEntity.status(HttpStatus.CREATED).body(notas.crear(yo, datos));
	}

	@PatchMapping("/notas/{id}")
	@PreAuthorize(ADMIN)
	public ResponseEntity<Void> editarNota(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@RequestBody NotaPersonalRequest datos) {
		notas.editar(yo, id, datos);
		return ResponseEntity.noContent().build();
	}

	@DeleteMapping("/notas/{id}")
	@PreAuthorize(ADMIN)
	public ResponseEntity<Void> borrarNota(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id) {
		notas.borrar(yo, id);
		return ResponseEntity.noContent().build();
	}
}
