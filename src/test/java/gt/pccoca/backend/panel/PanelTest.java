package gt.pccoca.backend.panel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import gt.pccoca.backend.PruebaApi;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class PanelTest extends PruebaApi {

	private String carlos;
	private String paola;
	private String oscar;

	@BeforeEach
	void entrarTodos() throws Exception {
		carlos = entrar("carlos");
		paola = entrar("paola");
		oscar = entrar("oscar");
	}

	private JsonNode campanita(String token) throws Exception {
		return leer(mvc.perform(con(token, get("/api/v1/notificaciones"))).andExpect(status().isOk()));
	}

	@Test
	void comentarioLlegaALaCampanitaYSeMarcaOElimina() throws Exception {
		mvc.perform(conJson(carlos, post("/api/v1/comentarios"), "{\"para\":\"oscar\",\"mensaje\":\"Se acabaron los folders\"}"))
				.andExpect(status().isCreated());

		JsonNode c = campanita(oscar);
		assertThat(c.get("sinLeer").asInt()).isEqualTo(1);
		JsonNode aviso = c.get("lista").get(0);
		assertThat(aviso.get("tipo").asString()).isEqualTo("comentario");
		assertThat(aviso.get("titulo").asString()).isEqualTo("Comentario de Carlos");
		assertThat(aviso.get("href").asString()).isEqualTo("/oscar/comentarios");
		assertThat(campanita(paola).get("lista").toString()).doesNotContain("Comentario de Carlos");
		mvc.perform(con(oscar, get("/api/v1/contadores")))
				.andExpect(jsonPath("$.comentarios").value(1))
				.andExpect(jsonPath("$.notificaciones").value(1))
				.andExpect(jsonPath("$.entradas").value(0));

		// Paola no puede marcar lo de Oscar: no le cambia nada.
		String id = aviso.get("id").asString();
		mvc.perform(conJson(paola, post("/api/v1/notificaciones/leidas"), "{\"ids\":[\"" + id + "\"]}"))
				.andExpect(status().isNoContent());
		assertThat(campanita(oscar).get("sinLeer").asInt()).isEqualTo(1);

		mvc.perform(conJson(oscar, post("/api/v1/notificaciones/leidas"), "{\"todas\":true}"))
				.andExpect(status().isNoContent());
		c = campanita(oscar);
		assertThat(c.get("sinLeer").asInt()).isZero();
		assertThat(c.get("lista").get(0).get("leida").asBoolean()).isTrue();

		mvc.perform(conJson(oscar, post("/api/v1/notificaciones/eliminar"), "{\"todas\":true}"))
				.andExpect(jsonPath("$.eliminadas").value(1));
		mvc.perform(con(oscar, get("/api/v1/notificaciones/todas"))).andExpect(jsonPath("$").isEmpty());

		// Al marcarlo entendido, el empleado recibe su aviso.
		String comentario = jdbc.queryForObject("SELECT id::text FROM comentario", String.class);
		mvc.perform(con(oscar, post("/api/v1/comentarios/" + comentario + "/entendido"))).andExpect(status().isNoContent());
		JsonNode delEmpleado = campanita(carlos);
		assertThat(delEmpleado.get("lista").get(0).get("titulo").asString())
				.isEqualTo("Oscar marcó tu comentario como entendido");
		mvc.perform(con(carlos, get("/api/v1/contadores"))).andExpect(jsonPath("$.notificaciones").value(1))
				.andExpect(jsonPath("$.pendientes").value(0));
	}

	@Test
	void recordatorioQueTocaAvisaEnTodosLados() throws Exception {
		LocalDate ayer = LocalDate.now(HoraGuatemala.ZONA).minusDays(1);
		mvc.perform(conJson(oscar, post("/api/v1/recordatorios"), "{\"titulo\":\"Mantenimiento de cámaras\",\"fecha\":\""
				+ ayer + "\",\"hora\":\"08:00\",\"repetir\":{\"unidad\":\"dias\",\"cada\":15},\"insistirHoras\":4}"))
				.andExpect(status().isCreated());

		JsonNode aviso = campanita(oscar).get("lista").get(0);
		assertThat(aviso.get("tipo").asString()).isEqualTo("recordatorio");
		assertThat(aviso.get("titulo").asString()).isEqualTo("Recordatorio: Mantenimiento de cámaras");
		assertThat(aviso.get("detalle").asString()).isEqualTo("Te avisa cada 4 horas hasta que lo marques como hecho");
		mvc.perform(con(oscar, get("/api/v1/contadores"))).andExpect(jsonPath("$.recordatorios").value(1));
		mvc.perform(con(oscar, get("/api/v1/dashboard")))
				.andExpect(jsonPath("$.recordatorios[0].titulo").value("Mantenimiento de cámaras"));
		assertThat(campanita(paola).get("lista").toString()).doesNotContain("Mantenimiento de cámaras");
	}

	@Test
	void dashboardsDeCadaQuien() throws Exception {
		mvc.perform(con(paola, get("/api/v1/dashboard")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.dueno").value("paola"))
				.andExpect(jsonPath("$.hoy.total").value(0))
				.andExpect(jsonPath("$.ayer.ventas").value(0))
				.andExpect(jsonPath("$.porCobrar.total").value(0))
				.andExpect(jsonPath("$.pedidosPorRecibir").value(0))
				.andExpect(jsonPath("$.atrasados").value(0))
				.andExpect(jsonPath("$.resumen.dia").value(LocalDate.now(HoraGuatemala.ZONA).toString()));
		mvc.perform(con(oscar, get("/api/v1/dashboard").param("dia", "2026-01-15")))
				.andExpect(jsonPath("$.dueno").value("oscar"))
				.andExpect(jsonPath("$.porCobrar").doesNotExist())
				.andExpect(jsonPath("$.resumen.dia").value("2026-01-15"));
		mvc.perform(con(oscar, get("/api/v1/dashboard").param("dia", "2999-01-01")))
				.andExpect(jsonPath("$.resumen.dia").value(LocalDate.now(HoraGuatemala.ZONA).toString()));
		mvc.perform(con(carlos, get("/api/v1/dashboard"))).andExpect(status().isForbidden());

		mvc.perform(con(carlos, get("/api/v1/dashboard/empleado")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.ventas.total").value(0))
				.andExpect(jsonPath("$.listos").isEmpty())
				.andExpect(jsonPath("$.porCobrar.cuentas").value(0))
				.andExpect(jsonPath("$.devolucionesHoy.cantidad").value(0));
		mvc.perform(con(paola, get("/api/v1/dashboard/empleado"))).andExpect(status().isForbidden());
	}
}
