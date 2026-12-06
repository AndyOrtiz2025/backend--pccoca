package gt.pccoca.backend.clientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import gt.pccoca.backend.PruebaApi;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

class ClienteTest extends PruebaApi {

	private static final byte[] PDF = "%PDF-1.4 papel del cliente".getBytes(StandardCharsets.US_ASCII);
	private static final byte[] EXE = "MZ ejecutable".getBytes(StandardCharsets.US_ASCII);

	private String paola;
	private String oscar;
	private String carlos;

	@BeforeEach
	void entrarTodos() throws Exception {
		paola = entrar("paola");
		oscar = entrar("oscar");
		carlos = entrar("carlos");
	}

	private String crear(String nombre) throws Exception {
		return leer(mvc.perform(conJson(paola, post("/api/v1/clientes"), "{\"nombre\":\"" + nombre + "\"}"))
				.andExpect(status().isCreated())).get("id").asString();
	}

	private JsonNode ficha(String id) throws Exception {
		return leer(mvc.perform(con(paola, get("/api/v1/clientes/" + id))).andExpect(status().isOk())).get("cliente");
	}

	private ResultActions dato(String id, String nombre, String valor) throws Exception {
		return mvc.perform(conJson(paola, post("/api/v1/clientes/" + id + "/datos"),
				"{\"nombre\":\"" + nombre + "\",\"valor\":\"" + valor + "\"}"));
	}

	private ResultActions subir(String id, String nombre, byte[] datos) throws Exception {
		return mvc.perform(multipart("/api/v1/clientes/" + id + "/archivos")
				.file(new MockMultipartFile("archivos", nombre, "application/octet-stream", datos))
				.header("Authorization", "Bearer " + paola));
	}

	@Test
	void soloPaolaVeLosClientes() throws Exception {
		String id = crear("Ana Ramírez");
		for (String token : new String[] { oscar, carlos }) {
			mvc.perform(con(token, get("/api/v1/clientes"))).andExpect(status().isForbidden());
			mvc.perform(con(token, get("/api/v1/clientes/" + id))).andExpect(status().isForbidden());
			mvc.perform(conJson(token, post("/api/v1/clientes"), "{\"nombre\":\"Otro\"}"))
					.andExpect(status().isForbidden());
		}
		mvc.perform(con(paola, get("/api/v1/clientes/" + java.util.UUID.randomUUID())))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Ese cliente no existe"));
	}

	@Test
	void crearRenombrarYBuscar() throws Exception {
		String ana = crear("  Ana   Ramírez ");
		String pedro = crear("Pedro Gómez");
		mvc.perform(conJson(paola, post("/api/v1/clientes"), "{\"nombre\":\"ana ramirez\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Ya existe un cliente llamado Ana Ramírez"));
		mvc.perform(conJson(paola, post("/api/v1/clientes"), "{\"nombre\":\"A\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Escribe el nombre"));
		mvc.perform(conJson(paola, patch("/api/v1/clientes/" + pedro), "{\"nombre\":\"Ana Ramírez\"}"))
				.andExpect(status().isConflict());
		mvc.perform(conJson(paola, patch("/api/v1/clientes/" + pedro), "{\"nombre\":\"Pedro Gómez López\"}"))
				.andExpect(status().isNoContent());

		dato(ana, "DPI", "1588256841306").andExpect(status().isNoContent());
		mvc.perform(con(paola, get("/api/v1/clientes")))
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].nombre").value("Ana Ramírez"))
				.andExpect(jsonPath("$[0].datos[0].valor").value("1588 25684 1306"))
				.andExpect(jsonPath("$[0].contrasenas").value(0))
				.andExpect(jsonPath("$[1].nombre").value("Pedro Gómez López"));
		mvc.perform(con(paola, get("/api/v1/clientes").param("q", "gomez")))
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].id").value(pedro));
		mvc.perform(con(paola, get("/api/v1/clientes").param("q", "8825684")))
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].id").value(ana));
	}

	@Test
	void datosConFormatoSegunSuNombre() throws Exception {
		String id = crear("Ana Ramírez");
		dato(id, "Teléfono", "54128890").andExpect(status().isNoContent());
		dato(id, "NIT", "4492019-k").andExpect(status().isNoContent());
		dato(id, "Correo", "Ana@Gmail.com").andExpect(status().isNoContent());
		dato(id, "Contador", "Lic. Mario Pérez").andExpect(status().isNoContent());
		dato(id, "Celular", "541").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("El teléfono lleva 8 números (ej. 5412-8890)"));
		dato(id, "DPI", "123").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("El DPI lleva 13 números (ej. 1588 25684 1306)"));
		dato(id, "", "x").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Escribe qué dato es"));

		JsonNode c = ficha(id);
		assertThat(c.get("datos").get(0).get("valor").asString()).isEqualTo("5412-8890");
		assertThat(c.get("datos").get(1).get("valor").asString()).isEqualTo("4492019-K");
		assertThat(c.get("datos").get(2).get("valor").asString()).isEqualTo("ana@gmail.com");
		String datoId = c.get("datos").get(3).get("id").asString();

		mvc.perform(conJson(paola, patch("/api/v1/clientes/" + id + "/datos/" + datoId),
				"{\"nombre\":\"Contador\",\"valor\":\"Licda. Rosa\"}")).andExpect(status().isNoContent());
		mvc.perform(con(paola, delete("/api/v1/clientes/" + id + "/datos/" + datoId))).andExpect(status().isNoContent());
		mvc.perform(con(paola, delete("/api/v1/clientes/" + id + "/datos/" + datoId))).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Ese dato ya no existe"));

		JsonNode sugerencias = leer(mvc.perform(con(paola, get("/api/v1/clientes/" + id))));
		assertThat(sugerencias.get("sugerenciasDatos").toString()).contains("DPI", "Correo", "Fecha de nacimiento")
				.doesNotContain("Contador");
	}

	@Test
	void fechasYOtrosDatosConFormatoFijo() throws Exception {
		String id = crear("Pedro Lázaro");
		java.time.LocalDate manana = java.time.LocalDate.now(gt.pccoca.backend.shared.time.HoraGuatemala.ZONA).plusDays(1);
		dato(id, "Fecha de nacimiento", "15/10/1992").andExpect(status().isNoContent());
		dato(id, "Fecha de nacimiento", "15/10/1992121303050").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Escribe la fecha como dd/mm/aaaa (ej. 15/10/1992)"));
		dato(id, "Cumpleaños", "31/02/1990").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Esa fecha no existe"));
		dato(id, "Nacimiento", manana.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("La fecha de nacimiento no puede ser después de hoy"));
		dato(id, "Fecha de nacimiento", "01/01/1850").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Revisa el año de nacimiento"));
		dato(id, "Vence DPI", "20/05/2031").andExpect(status().isNoContent());

		dato(id, "Número de cuenta", "301-0012345-6").andExpect(status().isNoContent());
		dato(id, "Número de cuenta", "abc").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("El número de cuenta lleva solo números (de 6 a 20)"));
		dato(id, "Afiliación IGSS", "1588 25684 1306").andExpect(status().isNoContent());
		dato(id, "IGSS", "123").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("La afiliación del IGSS lleva de 9 a 13 números"));
		dato(id, "Placa", "p 123abc").andExpect(status().isNoContent());
		dato(id, "Placa", "123").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Placa no válida (ej. P-123ABC)"));
		dato(id, "Pasaporte", "g1234 5678").andExpect(status().isNoContent());
		dato(id, "Pasaporte", "#$").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Pasaporte no válido (letras y números, de 6 a 12)"));

		JsonNode datos = ficha(id).get("datos");
		assertThat(datos.get(0).get("valor").asString()).isEqualTo("15/10/1992");
		assertThat(datos.get(2).get("valor").asString()).isEqualTo("301-0012345-6");
		assertThat(datos.get(3).get("valor").asString()).isEqualTo("1588256841306");
		assertThat(datos.get(4).get("valor").asString()).isEqualTo("P-123ABC");
		assertThat(datos.get(5).get("valor").asString()).isEqualTo("G12345678");
	}

	@Test
	void contrasenasCifradasYSoloConMostrar() throws Exception {
		String id = crear("Ana Ramírez");
		mvc.perform(conJson(paola, post("/api/v1/clientes/" + id + "/contrasenas"),
				"{\"servicio\":\"Banca en línea\",\"usuario\":\"ana\",\"contrasena\":\" Clave#2026 \",\"nota\":\"\"}"))
				.andExpect(status().isNoContent());
		assertThat(jdbc.queryForObject("SELECT contrasena_cifrada FROM contrasena_cliente", String.class))
				.startsWith("v1:").doesNotContain("Clave");

		JsonNode ficha = leer(mvc.perform(con(paola, get("/api/v1/clientes/" + id))));
		JsonNode p = ficha.get("cliente").get("contrasenas").get(0);
		assertThat(p.has("contrasena")).isFalse();
		assertThat(p.has("nota")).isFalse();
		assertThat(p.get("servicio").asString()).isEqualTo("Banca en línea");
		assertThat(ficha.get("sugerenciasServicios").toString()).contains("Agencia Virtual SAT", "Banca en línea");
		String url = "/api/v1/clientes/" + id + "/contrasenas/" + p.get("id").asString();

		mvc.perform(con(paola, get(url))).andExpect(status().isOk())
				.andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
				.andExpect(jsonPath("$.contrasena").value(" Clave#2026 "));
		mvc.perform(con(oscar, get(url))).andExpect(status().isForbidden());

		// Sin contraseña nueva se queda la que estaba.
		mvc.perform(conJson(paola, patch(url), "{\"servicio\":\"Banco\",\"contrasena\":\"\"}"))
				.andExpect(status().isNoContent());
		mvc.perform(con(paola, get(url))).andExpect(jsonPath("$.contrasena").value(" Clave#2026 "));
		mvc.perform(conJson(paola, patch(url), "{\"servicio\":\"Banco\",\"contrasena\":\"Nueva.1\"}"))
				.andExpect(status().isNoContent());
		mvc.perform(con(paola, get(url))).andExpect(jsonPath("$.contrasena").value("Nueva.1"));
		mvc.perform(conJson(paola, post("/api/v1/clientes/" + id + "/contrasenas"),
				"{\"servicio\":\"Gmail\",\"contrasena\":\"   \"}")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Escribe la contraseña"));

		mvc.perform(con(paola, delete(url))).andExpect(status().isNoContent());
		mvc.perform(con(paola, get(url))).andExpect(status().isNotFound());
	}

	@Test
	void archivosSeQuedanHastaQuePaolaLosQuite() throws Exception {
		String id = crear("Ana Ramírez");
		subir(id, "virus.pdf", EXE).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("virus.pdf: solo se aceptan PDF, JPG, PNG o WEBP"));
		JsonNode a = leer(subir(id, "C:\\docs\\dpi.pdf", PDF).andExpect(status().isCreated())).get(0);
		assertThat(a.get("nombre").asString()).isEqualTo("dpi.pdf");
		String archivoId = a.get("id").asString();

		mvc.perform(con(paola, get("/api/v1/clientes"))).andExpect(jsonPath("$[0].archivos").value(1));
		byte[] bajado = mvc.perform(con(paola, get("/api/v1/archivos/" + archivoId))).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsByteArray();
		assertThat(bajado).isEqualTo(PDF);
		mvc.perform(con(carlos, get("/api/v1/archivos/" + archivoId))).andExpect(status().isForbidden());
		mvc.perform(con(oscar, get("/api/v1/archivos/" + archivoId))).andExpect(status().isForbidden());

		mvc.perform(con(paola, delete("/api/v1/clientes/" + id + "/archivos/" + archivoId)))
				.andExpect(status().isNoContent());
		assertThat(ficha(id).get("archivos").isEmpty()).isTrue();
		mvc.perform(con(paola, get("/api/v1/archivos/" + archivoId))).andExpect(status().isNotFound());
	}

	@Test
	void notasSeEditanYQuedanMarcadas() throws Exception {
		String id = crear("Ana Ramírez");
		String notas = "/api/v1/clientes/" + id + "/notas";
		mvc.perform(conJson(paola, post(notas), "{\"texto\":\"Presenta IVA cada mes\"}")).andExpect(status().isNoContent());
		mvc.perform(conJson(paola, post(notas), "{\"texto\":\"Trae su DPI\"}")).andExpect(status().isNoContent());
		mvc.perform(conJson(paola, post(notas), "{\"texto\":\"  \"}")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Escribe la nota"));

		JsonNode lista = ficha(id).get("notas");
		assertThat(lista.get(0).get("texto").asString()).isEqualTo("Trae su DPI");
		String notaId = lista.get(1).get("id").asString();

		mvc.perform(conJson(paola, patch(notas + "/" + notaId), "{\"texto\":\"Presenta IVA cada mes\"}"))
				.andExpect(status().isNoContent());
		assertThat(ficha(id).get("notas").get(1).has("editada")).isFalse();
		mvc.perform(conJson(paola, patch(notas + "/" + notaId), "{\"texto\":\"Presenta IVA los primeros días\"}"))
				.andExpect(status().isNoContent());
		JsonNode editada = ficha(id).get("notas").get(1);
		assertThat(editada.get("texto").asString()).isEqualTo("Presenta IVA los primeros días");
		assertThat(editada.has("editada")).isTrue();

		mvc.perform(con(paola, delete(notas + "/" + notaId))).andExpect(status().isNoContent());
		mvc.perform(conJson(paola, patch(notas + "/" + notaId), "{\"texto\":\"x\"}")).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Esa nota ya no existe"));
	}

	@Test
	void desactivadoSeVePeroNoSeCambia() throws Exception {
		String id = crear("Comité de Feria");
		mvc.perform(conJson(paola, post("/api/v1/clientes/" + id + "/activo"), "{\"activo\":false}"))
				.andExpect(status().isNoContent());
		assertThat(ficha(id).get("activo").asBoolean()).isFalse();
		dato(id, "NIT", "8812345-K").andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Reactiva el cliente para hacerle cambios"));
		mvc.perform(conJson(paola, post("/api/v1/clientes/" + id + "/notas"), "{\"texto\":\"Hola\"}"))
				.andExpect(status().isConflict());
		subir(id, "dpi.pdf", PDF).andExpect(status().isConflict());

		mvc.perform(conJson(paola, post("/api/v1/clientes/" + id + "/activo"), "{\"activo\":true}"))
				.andExpect(status().isNoContent());
		dato(id, "NIT", "8812345-K").andExpect(status().isNoContent());
		mvc.perform(con(paola, get("/api/v1/clientes"))).andExpect(jsonPath("$[0].activo").value(true));
	}
}
