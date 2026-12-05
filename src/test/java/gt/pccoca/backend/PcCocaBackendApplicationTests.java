package gt.pccoca.backend;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

class PcCocaBackendApplicationTests extends PruebaIntegracion {

	@Autowired
	private WebApplicationContext contexto;

	@Autowired
	private JdbcTemplate jdbc;

	private MockMvc mvc;

	@BeforeEach
	void preparar() {
		mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
	}

	@Test
	void laSaludRespondeSinSesionYSinDetalles() throws Exception {
		mvc.perform(get("/actuator/health"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("UP"))
				.andExpect(jsonPath("$.components").doesNotExist());
	}

	@Test
	void todoLoDemasPideSesionConElFormatoDeError() throws Exception {
		mvc.perform(get("/api/v1/productos"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.status").value(401))
				.andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
				.andExpect(jsonPath("$.message").value("Tu sesión terminó. Vuelve a iniciar sesión."))
				.andExpect(jsonPath("$.path").value("/api/v1/productos"))
				.andExpect(jsonPath("$.timestamp").exists())
				.andExpect(jsonPath("$.fields").doesNotExist());
	}

	@Test
	void unPostSinCookiesNiSesionEs401() throws Exception {
		mvc.perform(post("/api/v1/ventas").contentType("application/json").content("{}"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
	}

	@Test
	void unaEscrituraConCookiesSeRechazaPorqueSoloLaMandariaUnNavegador() throws Exception {
		mvc.perform(post("/api/v1/ventas").header("Cookie", "pccoca_sesion=algo")
				.contentType("application/json").content("{}"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
		// Las lecturas con cookies no cambian nada: siguen el camino normal (401 sin sesión).
		mvc.perform(get("/api/v1/productos").header("Cookie", "pccoca_sesion=algo"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void laDocumentacionEstaApagadaFueraDeDesarrollo() throws Exception {
		mvc.perform(get("/api-docs")).andExpect(status().isUnauthorized());
		mvc.perform(get("/swagger-ui.html")).andExpect(status().isUnauthorized());
	}

	@Test
	void liquibaseCreoLasTablasBaseYLosContadoresEnCero() {
		assertThat(jdbc.queryForList("SELECT clave FROM contador_documento ORDER BY clave", String.class))
				.containsExactly("comprobante", "devolucion", "pedido");
		assertThat(jdbc.queryForObject("SELECT count(*) FROM idempotencia", Integer.class)).isNotNull();
	}
}
