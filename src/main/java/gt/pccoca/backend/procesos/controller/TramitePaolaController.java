package gt.pccoca.backend.procesos.controller;

import gt.pccoca.backend.procesos.dto.ProcesoResponse;
import gt.pccoca.backend.procesos.dto.TramitePaolaRequest;
import gt.pccoca.backend.procesos.service.TramitePaolaService;
import gt.pccoca.backend.shared.security.UsuarioActual;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Trámites que Paola hizo por su cuenta (sin pasar por el mostrador). Solo Paola. */
@RestController
@RequestMapping("/api/v1/tramites-de-paola")
@PreAuthorize("hasRole('PAOLA')")
public class TramitePaolaController {

	private final TramitePaolaService servicio;

	public TramitePaolaController(TramitePaolaService servicio) {
		this.servicio = servicio;
	}

	@PostMapping
	public ResponseEntity<ProcesoResponse> crear(@AuthenticationPrincipal UsuarioActual yo,
			@RequestBody TramitePaolaRequest datos) {
		return ResponseEntity.status(HttpStatus.CREATED).body(servicio.crear(yo, datos));
	}

	@DeleteMapping("/{id}")
	public ResponseEntity<Void> quitar(@AuthenticationPrincipal UsuarioActual yo, @PathVariable UUID id) {
		servicio.quitar(yo, id);
		return ResponseEntity.noContent().build();
	}
}
