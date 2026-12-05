package gt.pccoca.backend.usuarios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import gt.pccoca.backend.PruebaApi;
import org.junit.jupiter.api.Test;

class PerfilControllerTest extends PruebaApi {

	@Test
	void paolaVeSuPerfil() throws Exception {
		mvc.perform(con(entrar("paola"), get("/api/v1/perfil")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.usuario").value("paola"))
				.andExpect(jsonPath("$.correo").value("paola@pccoca.com"))
				.andExpect(jsonPath("$.rol").value("paola"));
	}

	@Test
	void elEmpleadoNoTienePerfil() throws Exception {
		mvc.perform(con(entrar("carlos"), get("/api/v1/perfil"))).andExpect(status().isForbidden());
	}

	@Test
	void editaNombreCorreoYTelefono() throws Exception {
		mvc.perform(conJson(entrar("oscar"), patch("/api/v1/perfil"), """
				{"nombre":"Oscar Coca","correo":"Oscar.Coca@Gmail.com","telefono":"4818-6937"}
				""")).andExpect(status().isNoContent());

		var oscar = usuarios.findByUsuario("oscar").orElseThrow();
		assertThat(oscar.getNombre()).isEqualTo("Oscar Coca");
		assertThat(oscar.getCorreo()).isEqualTo("oscar.coca@gmail.com");
		assertThat(oscar.getTelefono()).isEqualTo("4818-6937");
	}

	@Test
	void noPuedeUsarElCorreoDeOtraCuenta() throws Exception {
		mvc.perform(conJson(entrar("oscar"), patch("/api/v1/perfil"), """
				{"nombre":"Oscar","correo":"PAOLA@pccoca.com"}
				""")).andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Ese correo ya lo usa otra cuenta"));
	}

	@Test
	void cambiarMiContrasenaPideLaActualYCierraMisOtrasSesiones() throws Exception {
		String compu = entrar("paola");
		String telefono = entrar("paola");

		mvc.perform(conJson(compu, post("/api/v1/perfil/contrasena"), """
				{"actual":"equivocada1","nueva":"paola2027","confirmar":"paola2027"}
				""")).andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("La contraseña actual no es correcta"));
		mvc.perform(conJson(compu, post("/api/v1/perfil/contrasena"), """
				{"actual":"pccoca2026","nueva":"pccoca2026"}
				""")).andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("La nueva debe ser distinta a la actual"));

		mvc.perform(conJson(compu, post("/api/v1/perfil/contrasena"), """
				{"actual":"pccoca2026","nueva":"paola2027","confirmar":"paola2027"}
				""")).andExpect(status().isNoContent());

		// Sigo dentro en esta compu; el teléfono quedó fuera.
		mvc.perform(con(compu, get("/api/v1/auth/sesion"))).andExpect(status().isOk());
		mvc.perform(con(telefono, get("/api/v1/auth/sesion"))).andExpect(status().isUnauthorized());
		intentarEntrar("paola", "paola", "paola2027").andExpect(status().isOk());
	}
}
