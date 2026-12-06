package gt.pccoca.backend.comunicacion.controller;

import gt.pccoca.backend.comunicacion.dto.ListaRecordatoriosResponse;
import gt.pccoca.backend.comunicacion.dto.PosponerRequest;
import gt.pccoca.backend.comunicacion.dto.RecordatorioRequest;
import gt.pccoca.backend.comunicacion.dto.RecordatorioResponse;
import gt.pccoca.backend.comunicacion.service.RecordatorioService;
import gt.pccoca.backend.shared.security.UsuarioActual;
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
import org.springframework.web.bind.annotation.RestController;

/** Recordatorios de Paola y Oscar: cada quien los suyos. */
@RestController
@RequestMapping("/api/v1/recordatorios")
@PreAuthorize("hasAnyRole('PAOLA', 'OSCAR')")
public class RecordatorioController {

	private final RecordatorioService recordatorios;

	public RecordatorioController(RecordatorioService recordatorios) {
		this.recordatorios = recordatorios;
	}

	@GetMapping
	public ListaRecordatoriosResponse listar(@AuthenticationPrincipal UsuarioActual yo) {
		return recordatorios.listar(yo);
	}

	@PostMapping
	public ResponseEntity<RecordatorioResponse> crear(@AuthenticationPrincipal UsuarioActual yo,
			@RequestBody RecordatorioRequest datos) {
		return ResponseEntity.status(HttpStatus.CREATED).body(recordatorios.crear(yo, datos));
	}

	@PatchMapping("/{id}")
	public RecordatorioResponse editar(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@RequestBody RecordatorioRequest datos) {
		return recordatorios.editar(yo, id, datos);
	}

	@PostMapping("/{id}/hecho")
	public RecordatorioResponse hecho(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id) {
		return recordatorios.hecho(yo, id);
	}

	@PostMapping("/{id}/posponer")
	public RecordatorioResponse posponer(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id,
			@RequestBody PosponerRequest datos) {
		return recordatorios.posponer(yo, id, datos);
	}

	@PostMapping("/{id}/terminar")
	public ResponseEntity<Void> terminar(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id) {
		recordatorios.terminar(yo, id);
		return ResponseEntity.noContent().build();
	}

	@DeleteMapping("/{id}")
	public ResponseEntity<Void> eliminar(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id) {
		recordatorios.eliminar(yo, id);
		return ResponseEntity.noContent().build();
	}

	/** Quita todos los terminados de una vez. */
	@PostMapping("/vaciar")
	public Map<String, Integer> vaciar(@AuthenticationPrincipal UsuarioActual yo) {
		return Map.of("quitados", recordatorios.vaciarTerminados(yo));
	}
}
