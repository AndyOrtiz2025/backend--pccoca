package gt.pccoca.backend.panel.controller;

import gt.pccoca.backend.panel.dto.CampanitaResponse;
import gt.pccoca.backend.panel.dto.NotificacionResponse;
import gt.pccoca.backend.panel.dto.NotificacionesRequest;
import gt.pccoca.backend.panel.dto.Panel;
import gt.pccoca.backend.panel.service.NotificacionService;
import gt.pccoca.backend.panel.service.PanelService;
import gt.pccoca.backend.shared.security.UsuarioActual;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Campanita, números del menú y dashboards. Cada usuario ve solo lo suyo. */
@RestController
@RequestMapping("/api/v1")
public class PanelController {

	private final NotificacionService notificaciones;
	private final PanelService panel;

	public PanelController(NotificacionService notificaciones, PanelService panel) {
		this.notificaciones = notificaciones;
		this.panel = panel;
	}

	@GetMapping("/notificaciones")
	public CampanitaResponse campanita(@AuthenticationPrincipal UsuarioActual yo) {
		return notificaciones.campanita(yo);
	}

	@GetMapping("/notificaciones/todas")
	public List<NotificacionResponse> todas(@AuthenticationPrincipal UsuarioActual yo) {
		return notificaciones.todas(yo);
	}

	/** {@code ids} o {@code todas: true} (todas las sin leer). */
	@PostMapping("/notificaciones/leidas")
	public ResponseEntity<Void> leidas(@AuthenticationPrincipal UsuarioActual yo,
			@RequestBody NotificacionesRequest datos) {
		notificaciones.marcarLeidas(yo, datos.ids(), Boolean.TRUE.equals(datos.todas()));
		return ResponseEntity.noContent().build();
	}

	/** {@code ids} o {@code todas: true} (todas las leídas). */
	@PostMapping("/notificaciones/eliminar")
	public Map<String, Integer> eliminar(@AuthenticationPrincipal UsuarioActual yo,
			@RequestBody NotificacionesRequest datos) {
		return Map.of("eliminadas", notificaciones.eliminar(yo, datos.ids(), Boolean.TRUE.equals(datos.todas())));
	}

	@GetMapping("/contadores")
	public Map<String, Integer> contadores(@AuthenticationPrincipal UsuarioActual yo) {
		return panel.contadores(yo);
	}

	@GetMapping("/dashboard/empleado")
	@PreAuthorize("hasRole('EMPLEADO')")
	public Panel.ResumenEmpleado empleado(@AuthenticationPrincipal UsuarioActual yo) {
		return panel.empleado(yo);
	}

	/** {@code dia} (AAAA-MM-DD) es el del resumen del día; por defecto hoy. */
	@GetMapping("/dashboard")
	@PreAuthorize("hasAnyRole('PAOLA', 'OSCAR')")
	public Panel.Dashboard admin(@AuthenticationPrincipal UsuarioActual yo,
			@RequestParam(name = "dia", required = false) String dia) {
		return panel.admin(yo, dia);
	}
}
