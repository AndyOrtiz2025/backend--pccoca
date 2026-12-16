package gt.pccoca.backend.usuarios.controller;

import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.usuarios.dto.CambiarContrasenaRequest;
import gt.pccoca.backend.usuarios.dto.PerfilRequest;
import gt.pccoca.backend.usuarios.dto.UsuarioVista;
import gt.pccoca.backend.usuarios.service.PerfilService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Mi perfil: solo Paola y Oscar (el empleado no tiene perfil editable). */
@RestController
@RequestMapping("/api/v1/perfil")
@PreAuthorize("hasAnyRole('PAOLA', 'OSCAR')")
public class PerfilController {

	private final PerfilService perfil;

	public PerfilController(PerfilService perfil) {
		this.perfil = perfil;
	}

	@GetMapping
	public UsuarioVista obtener(@AuthenticationPrincipal UsuarioActual yo) {
		return perfil.obtener(yo);
	}

	@PatchMapping
	public ResponseEntity<Void> editar(@AuthenticationPrincipal UsuarioActual yo,
			@Valid @RequestBody PerfilRequest datos) {
		perfil.editar(yo, datos);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/contrasena")
	public ResponseEntity<Void> cambiarContrasena(@AuthenticationPrincipal UsuarioActual yo,
			@Valid @RequestBody CambiarContrasenaRequest datos) {
		perfil.cambiarContrasena(yo, datos.actual(), datos.nueva(), datos.confirmar());
		return ResponseEntity.noContent().build();
	}
}
