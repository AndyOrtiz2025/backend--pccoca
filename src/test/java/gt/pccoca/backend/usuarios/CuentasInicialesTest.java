package gt.pccoca.backend.usuarios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import gt.pccoca.backend.PruebaApi;
import gt.pccoca.backend.shared.security.Rol;
import gt.pccoca.backend.usuarios.service.CuentasIniciales;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class CuentasInicialesTest extends PruebaApi {

	@Autowired
	CuentasIniciales iniciales;

	@Test
	void creaLaCuentaSiNoExisteYConEllaSeEntra() throws Exception {
		jdbc.update("DELETE FROM usuario WHERE usuario = 'paola'");

		assertThat(iniciales.crear(Rol.PAOLA, "paola", "Paola", " Paola.Coca@Gmail.com ", CONTRASENA)).isTrue();

		var paola = usuarios.findByUsuario("paola").orElseThrow();
		assertThat(paola.getRol()).isEqualTo(Rol.PAOLA);
		assertThat(paola.getCorreo()).isEqualTo("paola.coca@gmail.com");
		mvc.perform(con(entrar("paola"), get("/api/v1/perfil")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.usuario").value("paola"));
	}

	@Test
	void siYaExisteOSinContrasenaNoHaceNada() {
		String antes = usuarios.findByUsuario("oscar").orElseThrow().getContrasenaHash();

		assertThat(iniciales.crear(Rol.OSCAR, "oscar", "Oscar", null, "otraClave123")).isFalse();
		jdbc.update("DELETE FROM usuario WHERE usuario = 'paola'");
		assertThat(iniciales.crear(Rol.PAOLA, "paola", "Paola", null, "")).isFalse();

		assertThat(usuarios.findByUsuario("oscar").orElseThrow().getContrasenaHash()).isEqualTo(antes);
		assertThat(usuarios.findByUsuario("paola")).isEmpty();
	}

	@Test
	void unaContrasenaDebilDetieneElArranqueConElMotivo() {
		jdbc.update("DELETE FROM usuario WHERE usuario = 'paola'");

		assertThatThrownBy(() -> iniciales.crear(Rol.PAOLA, "paola", "Paola", null, "corta"))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("Mínimo");
		assertThat(usuarios.findByUsuario("paola")).isEmpty();
	}
}
