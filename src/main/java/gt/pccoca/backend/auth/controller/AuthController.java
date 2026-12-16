package gt.pccoca.backend.auth.controller;

import gt.pccoca.backend.auth.dto.LoginRequest;
import gt.pccoca.backend.auth.dto.LoginResponse;
import gt.pccoca.backend.auth.dto.MensajeResponse;
import gt.pccoca.backend.auth.dto.OlvideRequest;
import gt.pccoca.backend.auth.dto.RestablecerRequest;
import gt.pccoca.backend.auth.dto.SesionResponse;
import gt.pccoca.backend.auth.service.AuthService;
import gt.pccoca.backend.auth.service.RestablecerService;
import gt.pccoca.backend.auth.service.SesionService;
import gt.pccoca.backend.shared.security.IpCliente;
import gt.pccoca.backend.shared.security.UsuarioActual;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Entrar, salir, la sesión actual y recuperar la contraseña. */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

	private final AuthService auth;
	private final SesionService sesiones;
	private final RestablecerService restablecer;

	public AuthController(AuthService auth, SesionService sesiones, RestablecerService restablecer) {
		this.auth = auth;
		this.sesiones = sesiones;
		this.restablecer = restablecer;
	}

	@PostMapping("/login")
	public LoginResponse entrar(@Valid @RequestBody LoginRequest datos, HttpServletRequest req) {
		return auth.entrar(datos, IpCliente.de(req));
	}

	/** La sesión actual (no la renueva: es una lectura). */
	@GetMapping("/sesion")
	public SesionResponse sesion(@AuthenticationPrincipal UsuarioActual yo) {
		return SesionResponse.de(yo);
	}

	/** El navegador avisa que una persona hizo clic o escribió: renueva la sesión. */
	@PostMapping("/actividad")
	public ResponseEntity<Void> actividad() {
		// La renovación la hace ActividadSesionFilter con toda escritura; aquí no hay más que hacer.
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/logout")
	public ResponseEntity<Void> salir(@AuthenticationPrincipal UsuarioActual yo) {
		sesiones.cerrar(yo.sesionId());
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/password/forgot")
	public MensajeResponse olvide(@Valid @RequestBody OlvideRequest datos, HttpServletRequest req) {
		restablecer.solicitar(datos.correo(), IpCliente.de(req));
		return new MensajeResponse(RestablecerService.MSG_ENVIADO);
	}

	@PostMapping("/password/reset")
	public ResponseEntity<Void> restablecer(@Valid @RequestBody RestablecerRequest datos) {
		restablecer.restablecer(datos.token(), datos.nueva(), datos.confirmar());
		return ResponseEntity.noContent().build();
	}
}
