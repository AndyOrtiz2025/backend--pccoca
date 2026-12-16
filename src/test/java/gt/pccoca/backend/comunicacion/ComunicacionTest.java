package gt.pccoca.backend.comunicacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import gt.pccoca.backend.PruebaApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ComunicacionTest extends PruebaApi {

	private String carlos;
	private String ana;
	private String paola;
	private String oscar;

	@BeforeEach
	void entrarTodos() throws Exception {
		carlos = entrar("carlos");
		ana = entrar("ana");
		paola = entrar("paola");
		oscar = entrar("oscar");
	}

	private String comentar(String token, String para, String mensaje) throws Exception {
		return leer(mvc.perform(conJson(token, post("/api/v1/comentarios"),
				"{\"para\":\"" + para + "\",\"mensaje\":\"" + mensaje + "\"}")).andExpect(status().isCreated()))
				.get("id").asString();
	}

	@Test
	void comentarioPasaDeEnviadoAVistoYEntendido() throws Exception {
		String id = comentar(carlos, "paola", "  Se acabaron los folders oficio  ");
		comentar(ana, "oscar", "La impresora 2 mancha");

		mvc.perform(con(carlos, get("/api/v1/comentarios/enviados")))
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].mensaje").value("Se acabaron los folders oficio"))
				.andExpect(jsonPath("$[0].estado").value("enviado"));
		mvc.perform(con(paola, get("/api/v1/comentarios")))
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].de").value("Carlos"))
				.andExpect(jsonPath("$[0].deUsuario").value("carlos"))
				.andExpect(jsonPath("$[0].visto").doesNotExist());
		mvc.perform(con(oscar, get("/api/v1/comentarios"))).andExpect(jsonPath("$[0].de").value("Ana"));

		mvc.perform(con(paola, post("/api/v1/comentarios/vistos"))).andExpect(jsonPath("$.marcados").value(1));
		mvc.perform(con(paola, post("/api/v1/comentarios/vistos"))).andExpect(jsonPath("$.marcados").value(0));
		mvc.perform(con(carlos, get("/api/v1/comentarios/enviados"))).andExpect(jsonPath("$[0].estado").value("visto"));

		// Oscar no puede marcar lo de Paola: es como si no existiera.
		mvc.perform(con(oscar, post("/api/v1/comentarios/" + id + "/entendido"))).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Ese comentario no existe"));
		mvc.perform(con(paola, post("/api/v1/comentarios/" + id + "/entendido"))).andExpect(status().isNoContent());
		mvc.perform(con(carlos, get("/api/v1/comentarios/enviados")))
				.andExpect(jsonPath("$[0].estado").value("entendido"));
	}

	@Test
	void reglasDeLosComentarios() throws Exception {
		mvc.perform(conJson(carlos, post("/api/v1/comentarios"), "{\"para\":\"ana\",\"mensaje\":\"Hola a todos\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Elige para quién es el comentario"));
		mvc.perform(conJson(carlos, post("/api/v1/comentarios"), "{\"para\":\"paola\",\"mensaje\":\" ok \"}"))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Escribe el comentario"));
		mvc.perform(conJson(paola, post("/api/v1/comentarios"), "{\"para\":\"oscar\",\"mensaje\":\"Hola Oscar\"}"))
				.andExpect(status().isForbidden());
		mvc.perform(con(carlos, get("/api/v1/comentarios"))).andExpect(status().isForbidden());
		mvc.perform(con(paola, get("/api/v1/comentarios/enviados"))).andExpect(status().isForbidden());
		// No se editan ni se borran.
		String id = comentar(carlos, "paola", "Ya no hay sobres");
		mvc.perform(conJson(carlos, patch("/api/v1/comentarios/" + id), "{\"mensaje\":\"Otro\"}"))
				.andExpect(status().is4xxClientError());
		mvc.perform(con(carlos, delete("/api/v1/comentarios/" + id))).andExpect(status().is4xxClientError());
		assertThat(jdbc.queryForObject("SELECT mensaje FROM comentario", String.class)).isEqualTo("Ya no hay sobres");
	}

	@Test
	void blockDeNotasDeCadaQuien() throws Exception {
		String id = leer(mvc.perform(conJson(paola, post("/api/v1/notas"),
				"{\"titulo\":\" Pedidos de diciembre \",\"contenido\":\"Papel de china dorado\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.titulo").value("Pedidos de diciembre"))
				.andExpect(jsonPath("$.dueno").value("paola"))).get("id").asString();
		mvc.perform(conJson(paola, post("/api/v1/notas"), "{\"titulo\":\"Otra\",\"contenido\":\"Folders\"}"))
				.andExpect(status().isCreated());
		mvc.perform(conJson(paola, post("/api/v1/notas"), "{\"titulo\":\"\",\"contenido\":\"x\"}"))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Escribe el título"));

		mvc.perform(con(oscar, get("/api/v1/notas"))).andExpect(jsonPath("$").isEmpty());
		mvc.perform(con(carlos, get("/api/v1/notas"))).andExpect(status().isForbidden());
		mvc.perform(con(paola, get("/api/v1/notas").param("q", "CHINA")))
				.andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(id));

		mvc.perform(conJson(oscar, patch("/api/v1/notas/" + id), "{\"titulo\":\"Mía\",\"contenido\":\"x\"}"))
				.andExpect(status().isNotFound());
		mvc.perform(conJson(paola, patch("/api/v1/notas/" + id), "{\"titulo\":\"Pedidos\",\"contenido\":\"Adornos\"}"))
				.andExpect(status().isNoContent());
		// La editada más reciente queda arriba.
		mvc.perform(con(paola, get("/api/v1/notas"))).andExpect(jsonPath("$[0].titulo").value("Pedidos"))
				.andExpect(jsonPath("$[0].contenido").value("Adornos"));

		mvc.perform(con(paola, delete("/api/v1/notas/" + id))).andExpect(status().isNoContent());
		mvc.perform(con(paola, delete("/api/v1/notas/" + id))).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Esa nota ya no existe"));
	}
}
