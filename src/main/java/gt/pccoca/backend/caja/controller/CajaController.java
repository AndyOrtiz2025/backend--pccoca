package gt.pccoca.backend.caja.controller;

import gt.pccoca.backend.caja.dto.Caja;
import gt.pccoca.backend.caja.dto.CuadreRequest;
import gt.pccoca.backend.caja.dto.ExternoRequest;
import gt.pccoca.backend.caja.service.CajaService;
import gt.pccoca.backend.shared.security.UsuarioActual;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Cuadre de caja: solo Paola. {@code dia} como "2026-12-07" y {@code mes} como "2026-12". */
@RestController
@RequestMapping("/api/v1/caja")
@PreAuthorize("hasRole('PAOLA')")
public class CajaController {

	private final CajaService caja;

	public CajaController(CajaService caja) {
		this.caja = caja;
	}

	@GetMapping("/dias/{dia}")
	public Caja.Dia dia(@AuthenticationPrincipal UsuarioActual yo, @PathVariable String dia) {
		return caja.dia(yo, dia);
	}

	@GetMapping("/meses/{mes}")
	public Caja.Mes mes(@AuthenticationPrincipal UsuarioActual yo, @PathVariable String mes) {
		return caja.mes(yo, mes);
	}

	@PostMapping("/dias/{dia}/externos")
	public Caja.Dia agregarExterno(@AuthenticationPrincipal UsuarioActual yo, @PathVariable String dia,
			@RequestBody ExternoRequest datos) {
		return caja.agregarExterno(yo, dia, datos);
	}

	@DeleteMapping("/dias/{dia}/externos/{id}")
	public Caja.Dia quitarExterno(@AuthenticationPrincipal UsuarioActual yo, @PathVariable String dia,
			@PathVariable UUID id) {
		return caja.quitarExterno(yo, dia, id);
	}

	@PostMapping("/dias/{dia}/cuadre")
	public Caja.Dia cuadrar(@AuthenticationPrincipal UsuarioActual yo, @PathVariable String dia,
			@RequestBody CuadreRequest datos) {
		return caja.cuadrar(yo, dia, datos);
	}
}
