package gt.pccoca.backend.reportes.controller;

import gt.pccoca.backend.reportes.dto.AdelantoRequest;
import gt.pccoca.backend.reportes.dto.GastoRequest;
import gt.pccoca.backend.reportes.dto.Reporte;
import gt.pccoca.backend.reportes.service.GastoService;
import gt.pccoca.backend.reportes.service.ReporteService;
import gt.pccoca.backend.shared.security.UsuarioActual;
import java.util.UUID;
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

/** Reporte mensual y gastos de Paola u Oscar (cada quien los suyos). */
@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('PAOLA', 'OSCAR')")
public class ReporteController {

	private final ReporteService reportes;
	private final GastoService gastos;

	public ReporteController(ReporteService reportes, GastoService gastos) {
		this.reportes = reportes;
		this.gastos = gastos;
	}

	/** {@code mes} como "2026-11". */
	@GetMapping("/reportes/{mes}")
	public Reporte reporte(@AuthenticationPrincipal UsuarioActual yo, @PathVariable String mes) {
		return reportes.obtener(yo, mes);
	}

	@PostMapping("/gastos")
	public ResponseEntity<Void> agregar(@AuthenticationPrincipal UsuarioActual yo, @RequestBody GastoRequest datos) {
		gastos.agregar(yo, datos);
		return ResponseEntity.noContent().build();
	}

	/** El {@code id} puede ser el de un fijo que venía del mes anterior: al editarlo, el mes queda anotado. */
	@PatchMapping("/gastos/{id}")
	public ResponseEntity<Void> editar(@AuthenticationPrincipal UsuarioActual yo, @PathVariable String id,
			@RequestBody GastoRequest datos) {
		gastos.editar(yo, id, datos);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/gastos/{id}/adelantos")
	public ResponseEntity<Void> adelanto(@AuthenticationPrincipal UsuarioActual yo, @PathVariable String id,
			@RequestBody AdelantoRequest datos) {
		gastos.agregarAdelanto(yo, id, datos);
		return ResponseEntity.noContent().build();
	}

	@DeleteMapping("/gastos/{id}/adelantos/{adelantoId}")
	public ResponseEntity<Void> quitarAdelanto(@AuthenticationPrincipal UsuarioActual yo, @PathVariable String id,
			@PathVariable UUID adelantoId, @RequestParam String mes) {
		gastos.quitarAdelanto(yo, id, adelantoId, mes);
		return ResponseEntity.noContent().build();
	}

	@DeleteMapping("/gastos/{id}")
	public ResponseEntity<Void> quitar(@AuthenticationPrincipal UsuarioActual yo, @PathVariable String id,
			@RequestParam String mes) {
		gastos.quitar(yo, id, mes);
		return ResponseEntity.noContent().build();
	}
}
