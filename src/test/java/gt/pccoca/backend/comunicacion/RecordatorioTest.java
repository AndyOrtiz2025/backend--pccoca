package gt.pccoca.backend.comunicacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import gt.pccoca.backend.PruebaApi;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

class RecordatorioTest extends PruebaApi {

	private static final LocalDate HOY = LocalDate.now(HoraGuatemala.ZONA);

	private String paola;
	private String oscar;

	@BeforeEach
	void entrarTodos() throws Exception {
		paola = entrar("paola");
		oscar = entrar("oscar");
	}

	private static String datos(String titulo, LocalDate fecha, String unidad, int cada, String extra) {
		return "{\"titulo\":\"" + titulo + "\",\"fecha\":\"" + fecha + "\",\"hora\":\"08:00\",\"repetir\":{\"unidad\":\""
				+ unidad + "\",\"cada\":" + cada + "},\"insistirHoras\":24" + extra + "}";
	}

	private ResultActions crear(String token, String cuerpo) throws Exception {
		return mvc.perform(conJson(token, post("/api/v1/recordatorios"), cuerpo));
	}

	private String id(ResultActions r) throws Exception {
		return leer(r.andExpect(status().isCreated())).get("id").asString();
	}

	private ResultActions accion(String token, String id, String que) throws Exception {
		return mvc.perform(con(token, post("/api/v1/recordatorios/" + id + "/" + que)));
	}

	@Test
	void hechoPasaALaSiguienteVezYNoSeAdelanta() throws Exception {
		String mensual = id(crear(paola, datos("Declaración mensual", HOY.minusDays(1), "meses", 1, ",\"nota\":\" \""))
				.andExpect(jsonPath("$.toca").value(true))
				.andExpect(jsonPath("$.llego").value(true))
				.andExpect(jsonPath("$.vez").value(0))
				.andExpect(jsonPath("$.nota").doesNotExist())
				.andExpect(jsonPath("$.inicio").value(HOY.minusDays(1) + "T08:00")));
		JsonNode r = leer(accion(paola, mensual, "hecho").andExpect(status().isOk())
				.andExpect(jsonPath("$.vez").value(1))
				.andExpect(jsonPath("$.toca").value(false))
				.andExpect(jsonPath("$.terminado").doesNotExist()));
		assertThat(Instant.parse(r.get("proxima").asString())).isAfter(Instant.now());
		assertThat(r.has("ultimoHecho")).isTrue();
		accion(paola, mensual, "hecho").andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.startsWith("Todavía no llega la fecha (")));

		String unaVez = id(crear(paola, datos("Llamar a la SAT", HOY.minusDays(3), "una_vez", 9, "")));
		accion(paola, unaVez, "hecho").andExpect(jsonPath("$.terminado.motivo").value("hecho"))
				.andExpect(jsonPath("$.repetir.cada").value(1));
	}

	@Test
	void posponerTerminarEliminarYVaciar() throws Exception {
		String id = id(crear(paola, datos("Pagar el internet", HOY.minusDays(1), "dias", 15, "")));
		mvc.perform(conJson(paola, post("/api/v1/recordatorios/" + id + "/posponer"), "{\"opcion\":\"1h\"}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.toca").value(false))
				.andExpect(jsonPath("$.llego").value(true));
		mvc.perform(conJson(paola, post("/api/v1/recordatorios/" + id + "/posponer"),
				"{\"fecha\":\"" + HOY.minusDays(2) + "\",\"hora\":\"08:00\"}")).andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Elige una fecha y hora que todavía no haya pasado"));
		mvc.perform(conJson(paola, post("/api/v1/recordatorios/" + id + "/posponer"), "{\"opcion\":\"manana\"}"))
				.andExpect(status().isOk());

		mvc.perform(con(paola, delete("/api/v1/recordatorios/" + id))).andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Primero termina el recordatorio"));
		accion(paola, id, "terminar").andExpect(status().isNoContent());
		mvc.perform(conJson(paola, patch("/api/v1/recordatorios/" + id), datos("Otro", HOY, "dias", 1, "")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Ese recordatorio ya está terminado"));

		String otro = id(crear(paola, datos("Renovar antivirus", HOY.plusDays(10), "anios", 1, "")));
		String tercero = id(crear(paola, datos("Cobrar a la escuela", HOY.plusDays(2), "semanas", 2, "")));
		accion(paola, otro, "terminar").andExpect(status().isNoContent());
		mvc.perform(con(paola, get("/api/v1/recordatorios")))
				.andExpect(jsonPath("$.activos.length()").value(1))
				.andExpect(jsonPath("$.activos[0].id").value(tercero))
				.andExpect(jsonPath("$.terminados.length()").value(2))
				.andExpect(jsonPath("$.terminados[0].id").value(otro))
				.andExpect(jsonPath("$.terminados[1].terminado.motivo").value("terminado"));

		mvc.perform(con(paola, delete("/api/v1/recordatorios/" + otro))).andExpect(status().isNoContent());
		mvc.perform(con(paola, post("/api/v1/recordatorios/vaciar"))).andExpect(jsonPath("$.quitados").value(1));
		mvc.perform(con(paola, get("/api/v1/recordatorios"))).andExpect(jsonPath("$.terminados").isEmpty())
				.andExpect(jsonPath("$.activos.length()").value(1));
	}

	@Test
	void cadaQuienLosSuyosYElClienteEsDePaola() throws Exception {
		String cliente = leer(mvc.perform(conJson(paola, post("/api/v1/clientes"), "{\"nombre\":\"Ana Ramírez\"}")))
				.get("id").asString();
		String id = id(crear(paola, datos("IVA de Ana", HOY.plusDays(5), "meses", 1, ",\"clienteId\":\"" + cliente + "\""))
				.andExpect(jsonPath("$.clienteNombre").value("Ana Ramírez"))
				.andExpect(jsonPath("$.clienteId").value(cliente)));

		mvc.perform(con(oscar, get("/api/v1/recordatorios"))).andExpect(jsonPath("$.activos").isEmpty());
		accion(oscar, id, "terminar").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Ese recordatorio no existe"));
		crear(oscar, datos("Cámaras", HOY, "dias", 15, ",\"clienteId\":\"" + cliente + "\""))
				.andExpect(status().isForbidden());
		mvc.perform(con(entrar("carlos"), get("/api/v1/recordatorios"))).andExpect(status().isForbidden());

		mvc.perform(conJson(paola, post("/api/v1/clientes/" + cliente + "/activo"), "{\"activo\":false}"));
		crear(paola, datos("Otro de Ana", HOY, "meses", 1, ",\"clienteId\":\"" + cliente + "\""))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Ese cliente no existe o está desactivado"));
	}

	@Test
	void revisaLoQueSeEscribe() throws Exception {
		crear(paola, datos("ab", HOY, "dias", 1, "")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Escribe qué te recuerdo (mínimo 3 letras)"));
		crear(paola, datos("Pagar luz", HOY, "horas", 1, "")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Elige cada cuánto se repite"));
		crear(paola, datos("Pagar luz", HOY, "dias", 400, "")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Máximo 365"));
		crear(paola, "{\"titulo\":\"Pagar luz\",\"fecha\":\"2026-02-30\",\"hora\":\"08:00\","
				+ "\"repetir\":{\"unidad\":\"una_vez\"},\"insistirHoras\":24}").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Elige la fecha"));
		crear(paola, "{\"titulo\":\"Pagar luz\",\"fecha\":\"" + HOY + "\",\"hora\":\"08:00\","
				+ "\"repetir\":{\"unidad\":\"una_vez\"},\"insistirHoras\":5}").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Elige cada cuánto"));
	}
}
