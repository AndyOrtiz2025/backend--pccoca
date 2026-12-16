package gt.pccoca.backend.procesos;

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
import gt.pccoca.backend.procesos.service.ProcesoService;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

class ProcesoTest extends PruebaApi {

	private static final byte[] PDF = "%PDF-1.4 documento de prueba".getBytes(StandardCharsets.US_ASCII);
	private static final byte[] EXE = "MZ ejecutable".getBytes(StandardCharsets.US_ASCII);

	@Autowired
	private ProcesoService procesoService;

	private String carlos;
	private String paola;
	private String oscar;
	private String nit;
	private String office;
	private String camaras;

	@BeforeEach
	void catalogo() throws Exception {
		carlos = entrar("carlos");
		paola = entrar("paola");
		oscar = entrar("oscar");
		String sat = leer(mvc.perform(conJson(paola, post("/api/v1/tramites/modulos"), "{\"nombre\":\"SAT\"}")))
				.get("id").asString();
		nit = leer(mvc.perform(conJson(paola, post("/api/v1/tramites"), "{\"moduloId\":\"" + sat
				+ "\",\"nombre\":\"NIT por primera vez\",\"requisitos\":[\"DPI escaneado\",\"Recibo de luz\"],"
				+ "\"precio\":{\"tipo\":\"fijo\",\"monto\":80},\"tarjetaSat\":true}"))).get("id").asString();
		office = leer(mvc.perform(conJson(oscar, post("/api/v1/servicios"), "{\"nombre\":\"Office\",\"icono\":\"key-round\","
				+ "\"precio\":{\"tipo\":\"pendiente\"},\"opciones\":[{\"nombre\":\"6 meses\",\"precio\":150},"
				+ "{\"nombre\":\"1 año\",\"precio\":250}]}"))).get("id").asString();
		camaras = leer(mvc.perform(conJson(oscar, post("/api/v1/servicios"),
				"{\"nombre\":\"Cámaras\",\"icono\":\"cctv\",\"precio\":{\"tipo\":\"pendiente\"}}"))).get("id").asString();
	}

	// ─── Ayudas ───

	private static String datosTramite(String tramite, String pago) {
		return "{\"cliente\":{\"nombre\":\"María López\",\"telefono\":\"5412-8890\"},\"tramiteId\":\"" + tramite
				+ "\",\"documentos\":[{\"nombre\":\"DPI escaneado\",\"entregado\":true},{\"nombre\":\"Inventado\","
				+ "\"entregado\":true}],\"pago\":" + pago + ",\"datosCliente\":\"correo: maria@gmail.com\","
				+ "\"notas\":\"Viene el lunes\"}";
	}

	private ResultActions enviarTramite(String datos, MockMultipartFile... archivos) throws Exception {
		MockMultipartHttpServletRequestBuilder p = multipart("/api/v1/entradas/tramite");
		p.file(new MockMultipartFile("datos", "", MediaType.APPLICATION_JSON_VALUE, datos.getBytes(StandardCharsets.UTF_8)));
		for (MockMultipartFile a : archivos) {
			p.file(a);
		}
		return mvc.perform(p.header("Authorization", "Bearer " + carlos));
	}

	private static MockMultipartFile archivo(String nombre, byte[] datos) {
		return new MockMultipartFile("archivos", nombre, "application/octet-stream", datos);
	}

	private String entradaTramite(String pago) throws Exception {
		return leer(enviarTramite(datosTramite(nit, pago), archivo("dpi.pdf", PDF)).andExpect(status().isCreated()))
				.get("id").asString();
	}

	private JsonNode convertir(String token, String entrada) throws Exception {
		return leer(mvc.perform(con(token, post("/api/v1/entradas/" + entrada + "/convertir")))
				.andExpect(status().isCreated()));
	}

	private String servicio(String cuerpoExtra) throws Exception {
		return leer(mvc.perform(conJson(carlos, post("/api/v1/entradas/servicio"),
				"{\"cliente\":{\"nombre\":\"Juan\"},\"equipo\":\"Laptop\",\"marcaModelo\":\"HP 240\","
						+ "\"falla\":\"No enciende\",\"accesorios\":[\"Cargador\",\" \"]" + cuerpoExtra + "}"))
				.andExpect(status().isCreated())).get("id").asString();
	}

	private ResultActions estado(String token, String proceso, String nuevo) throws Exception {
		return mvc.perform(conJson(token, post("/api/v1/procesos/" + proceso + "/estado"), "{\"estado\":\"" + nuevo + "\"}"));
	}

	// ─── Entradas ───

	@Test
	void entradaDeTramiteConDocumentosCifradosYSoloParaPaola() throws Exception {
		JsonNode e = leer(enviarTramite(datosTramite(nit, "{\"estado\":\"pendiente\"}"), archivo("C:\\fotos\\dpi.pdf", PDF))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.tramiteNombre").value("SAT · NIT por primera vez"))
				.andExpect(jsonPath("$.enviadaPor").value("Carlos"))
				.andExpect(jsonPath("$.documentos.length()").value(2))
				.andExpect(jsonPath("$.documentos[0].entregado").value(true))
				.andExpect(jsonPath("$.documentos[1].entregado").value(false))
				.andExpect(jsonPath("$.archivos[0].nombre").value("dpi.pdf"))
				.andExpect(jsonPath("$.archivos[0].tipo").value("application/pdf"))
				.andExpect(jsonPath("$.datosCliente").doesNotExist()));
		String archivoId = e.get("archivos").get(0).get("id").asString();
		assertThat(jdbc.queryForObject("SELECT datos_cliente FROM entrada", String.class)).startsWith("v1:")
				.doesNotContain("maria");

		mvc.perform(con(paola, get("/api/v1/entradas")))
				.andExpect(jsonPath("$[0].datosCliente").value("correo: maria@gmail.com"))
				.andExpect(jsonPath("$[0].leida").value(false));
		mvc.perform(con(oscar, get("/api/v1/entradas"))).andExpect(jsonPath("$").isEmpty());

		byte[] bajado = mvc.perform(con(paola, get("/api/v1/archivos/" + archivoId)))
				.andExpect(status().isOk())
				.andExpect(header().string("X-Nombre-Archivo", "dpi.pdf"))
				.andReturn().getResponse().getContentAsByteArray();
		assertThat(bajado).isEqualTo(PDF);
		mvc.perform(con(carlos, get("/api/v1/archivos/" + archivoId))).andExpect(status().isForbidden());
		mvc.perform(con(oscar, get("/api/v1/archivos/" + archivoId))).andExpect(status().isForbidden());
	}

	@Test
	void reglasDeLaEntradaDeTramite() throws Exception {
		enviarTramite(datosTramite(nit, "{\"estado\":\"pendiente\"}"), archivo("virus.pdf", EXE))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("virus.pdf: solo se aceptan PDF, JPG, PNG o WEBP"));
		MockMultipartFile[] seis = new MockMultipartFile[6];
		for (int i = 0; i < 6; i++) {
			seis[i] = archivo("doc" + i + ".pdf", PDF);
		}
		enviarTramite(datosTramite(nit, "{\"estado\":\"pendiente\"}"), seis)
				.andExpect(jsonPath("$.message").value("Máximo 5 archivos por entrada"));
		enviarTramite(datosTramite(nit, "{\"estado\":\"anticipo\",\"anticipo\":80}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("El anticipo cubre todo el precio: marca el pago como Cancelado"));
		mvc.perform(conJson(paola, post("/api/v1/tramites/" + nit + "/activo"), "{\"activo\":false}"));
		enviarTramite(datosTramite(nit, "{\"estado\":\"pendiente\"}"))
				.andExpect(jsonPath("$.message").value("Ese trámite ya no está en el catálogo"));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM entrada", Integer.class)).isZero();
	}

	@Test
	void entradaDeServicioConElPrecioDelCatalogo() throws Exception {
		String id = servicio(",\"servicioId\":\"" + office + "\",\"opcionId\":\""
				+ jdbc.queryForObject("SELECT id FROM opcion_servicio WHERE nombre = '1 año'", UUID.class) + "\"");
		mvc.perform(con(oscar, get("/api/v1/entradas")))
				.andExpect(jsonPath("$[0].id").value(id))
				.andExpect(jsonPath("$[0].cobro.total").value(250.0))
				.andExpect(jsonPath("$[0].cobro.detalle").value("Office · 1 año"))
				.andExpect(jsonPath("$[0].accesorios.length()").value(1))
				.andExpect(jsonPath("$[0].archivos").doesNotExist());
		mvc.perform(con(paola, get("/api/v1/entradas"))).andExpect(jsonPath("$").isEmpty());

		mvc.perform(conJson(carlos, post("/api/v1/entradas/servicio"), "{\"cliente\":{\"nombre\":\"Juan\"},"
				+ "\"servicioId\":\"" + office + "\",\"equipo\":\"Laptop\",\"falla\":\"Licencia\",\"accesorios\":[]}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Elige una opción de \"Office\""));
		mvc.perform(conJson(carlos, post("/api/v1/entradas/servicio"), "{\"cliente\":{\"nombre\":\"Juan\"},"
				+ "\"opcionId\":\"x\",\"equipo\":\"Laptop\",\"falla\":\"Licencia\",\"accesorios\":[]}"))
				.andExpect(jsonPath("$.message").value("Elige primero el servicio"));
		mvc.perform(conJson(carlos, post("/api/v1/entradas/servicio"), "{\"cliente\":{\"nombre\":\"Juan\"},"
				+ "\"equipo\":\"Tablet\",\"falla\":\"Licencia\",\"accesorios\":[]}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Elige el tipo de equipo"));
		// Sin precio fijo: Oscar lo define al revisar.
		servicio(",\"servicioId\":\"" + camaras + "\"");
		mvc.perform(con(oscar, get("/api/v1/entradas"))).andExpect(jsonPath("$[0].cobro").doesNotExist());
		mvc.perform(conJson(paola, post("/api/v1/entradas/servicio"), "{}")).andExpect(status().isForbidden());
	}

	// ─── Pasar a En proceso ───

	@Test
	void pasarAEnProcesoConLoQueSeAcordoEnMostrador() throws Exception {
		String entrada = entradaTramite("{\"estado\":\"anticipo\",\"anticipo\":30}");
		mvc.perform(con(oscar, post("/api/v1/entradas/" + entrada + "/convertir"))).andExpect(status().isNotFound());
		JsonNode p = convertir(paola, entrada);
		assertThat(p.get("responsable").asString()).isEqualTo("paola");
		assertThat(p.get("estado").asString()).isEqualTo("recibido");
		assertThat(p.get("cobro").get("total").asDouble()).isEqualTo(80.0);
		assertThat(p.get("cobro").get("anticipo").asDouble()).isEqualTo(30.0);
		assertThat(p.get("pagoEntrada").get("estado").asString()).isEqualTo("anticipo");
		assertThat(p.get("llevaTarjetaSat").asBoolean()).isTrue();
		assertThat(p.get("notas").get(0).get("texto").asString()).isEqualTo("Viene el lunes");
		assertThat(p.get("notas").get(0).get("delMostrador").asBoolean()).isTrue();
		assertThat(p.get("notas").get(0).get("usuario").asString()).isEqualTo("carlos");

		mvc.perform(con(paola, get("/api/v1/entradas"))).andExpect(jsonPath("$").isEmpty());
		mvc.perform(con(paola, post("/api/v1/entradas/" + entrada + "/convertir")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Esa entrada ya está En proceso"));
		mvc.perform(con(paola, get("/api/v1/procesos"))).andExpect(jsonPath("$.length()").value(1));
		mvc.perform(con(oscar, get("/api/v1/procesos"))).andExpect(jsonPath("$").isEmpty());
	}

	@Test
	void descartarLaMandaAlHistorial() throws Exception {
		String entrada = entradaTramite("{\"estado\":\"pendiente\"}");
		mvc.perform(con(paola, post("/api/v1/entradas/" + entrada + "/leida"))).andExpect(status().isNoContent());
		mvc.perform(con(paola, post("/api/v1/entradas/" + entrada + "/descartar"))).andExpect(status().isNoContent());
		mvc.perform(con(paola, post("/api/v1/entradas/" + entrada + "/descartar")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Esa entrada ya se descartó"));
		mvc.perform(con(paola, get("/api/v1/historial")))
				.andExpect(jsonPath("$.descartadas[0].descartada.por").value("Paola"))
				.andExpect(jsonPath("$.entregados").isEmpty());
	}

	// ─── En proceso ───

	@Test
	void deRecibidoAListoYElMostradorLoEntrega() throws Exception {
		String proceso = convertir(paola, entradaTramite("{\"estado\":\"cancelado\"}")).get("id").asString();
		mvc.perform(con(carlos, post("/api/v1/procesos/" + proceso + "/entregar")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Solo se puede entregar cuando está Listo para entregar"));
		estado(paola, proceso, "recibido").andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("No se puede cambiar a ese estado"));
		estado(oscar, proceso, "listo").andExpect(status().isNotFound());
		estado(paola, proceso, "listo").andExpect(status().isOk())
				.andExpect(jsonPath("$.listoDesde").exists())
				.andExpect(jsonPath("$.cobro.anticipo").value(80.0));
		mvc.perform(con(carlos, get("/api/v1/procesos"))).andExpect(jsonPath("$[0].estado").value("listo"));

		mvc.perform(con(carlos, post("/api/v1/procesos/" + proceso + "/entregar"))).andExpect(status().isNoContent());
		mvc.perform(con(carlos, get("/api/v1/procesos"))).andExpect(jsonPath("$").isEmpty());
		// El día de la entrega: en el resumen del día de Paola y en el cuadre de caja (con su cantidad).
		mvc.perform(con(paola, get("/api/v1/dashboard")))
				.andExpect(jsonPath("$.resumen.entregados[0].nombre").value("SAT · NIT por primera vez"))
				.andExpect(jsonPath("$.resumen.entregados[0].cobrado").value(80.0))
				.andExpect(jsonPath("$.resumen.entregados[0].entregadoPor").value("Carlos"));
		mvc.perform(con(oscar, get("/api/v1/dashboard"))).andExpect(jsonPath("$.resumen.entregados").isEmpty());
		String hoy = java.time.LocalDate.now(java.time.ZoneId.of("America/Guatemala")).toString();
		mvc.perform(con(paola, get("/api/v1/caja/dias/" + hoy)))
				.andExpect(jsonPath("$.sistema.tramites").value(80.0))
				.andExpect(jsonPath("$.sistema.cantidades.tramites").value(1))
				.andExpect(jsonPath("$.porEmpleado[0].nombre").value("Carlos"));
		estado(paola, proceso, "en_proceso").andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Ya se entregó al cliente"));
		mvc.perform(con(paola, get("/api/v1/historial")))
				.andExpect(jsonPath("$.entregados[0].entrega.entregadoPor").value("Carlos"));
		mvc.perform(con(paola, post("/api/v1/historial/vaciar"))).andExpect(jsonPath("$.quitados").value(1));
		mvc.perform(con(paola, get("/api/v1/historial")))
				.andExpect(jsonPath("$.entregados").isEmpty())
				.andExpect(jsonPath("$.ultimoVaciado").exists());
	}

	@Test
	void elCobroRespetaLoQueElClienteYaDejo() throws Exception {
		String tramite = convertir(paola, entradaTramite("{\"estado\":\"anticipo\",\"anticipo\":30}")).get("id").asString();
		mvc.perform(conJson(paola, post("/api/v1/procesos/" + tramite + "/cobro"), "{\"total\":20}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("El cliente ya dejó Q 30.00: el total no puede ser menor"));
		mvc.perform(conJson(paola, post("/api/v1/procesos/" + tramite + "/cobro"), "{\"total\":95,\"detalle\":\"Con multa\"}"))
				.andExpect(jsonPath("$.cobro.total").value(95.0))
				.andExpect(jsonPath("$.cobro.anticipo").value(30.0))
				.andExpect(jsonPath("$.cobro.detalle").value("Con multa"));

		String sinPrecio = convertir(oscar, servicio(",\"servicioId\":\"" + camaras + "\"")).get("id").asString();
		mvc.perform(conJson(oscar, post("/api/v1/procesos/" + sinPrecio + "/cobro"), "{\"total\":150.5,\"detalle\":\"Revisión\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.cobro.total").value(150.5))
				.andExpect(jsonPath("$.cobro.anticipo").doesNotExist())
				.andExpect(jsonPath("$.accesorios[0]").value("Cargador"));
		mvc.perform(conJson(oscar, post("/api/v1/procesos/" + sinPrecio + "/cobro"), "{\"total\":1.005}"))
				.andExpect(jsonPath("$.message").value("Máximo 2 decimales"));
	}

	@Test
	void notasQueSeEnvianYCadaQuienEditaLasSuyas() throws Exception {
		String proceso = convertir(paola, entradaTramite("{\"estado\":\"pendiente\"}")).get("id").asString();
		String url = "/api/v1/procesos/" + proceso + "/notas";
		mvc.perform(conJson(paola, post(url), "{\"texto\":\"El trámite está en proceso, revisar por favor\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.notas.length()").value(2))
				.andExpect(jsonPath("$.notas[1].autor").value("Paola"))
				.andExpect(jsonPath("$.notas[1].delMostrador").doesNotExist());
		JsonNode p = leer(mvc.perform(conJson(carlos, post(url), "{\"texto\":\"Ya lo cobré\"}")));
		String deCarlos = p.get("notas").get(2).get("id").asString();
		String dePaola = p.get("notas").get(1).get("id").asString();
		assertThat(p.get("notas").get(2).get("delMostrador").asBoolean()).isTrue();

		mvc.perform(conJson(carlos, patch(url + "/" + deCarlos), "{\"texto\":\"Ya lo cobré completo\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.notas[2].texto").value("Ya lo cobré completo"))
				.andExpect(jsonPath("$.notas[2].editada").exists());
		mvc.perform(conJson(carlos, patch(url + "/" + dePaola), "{\"texto\":\"Cambiado\"}"))
				.andExpect(status().isForbidden());
		mvc.perform(conJson(entrar("ana"), patch(url + "/" + deCarlos), "{\"texto\":\"Cambiado\"}"))
				.andExpect(status().isForbidden());
		mvc.perform(conJson(paola, post(url), "{\"texto\":\"x\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Escribe la nota"));

		estado(paola, proceso, "listo");
		mvc.perform(con(carlos, post("/api/v1/procesos/" + proceso + "/entregar")));
		mvc.perform(conJson(carlos, post(url), "{\"texto\":\"Otra\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Ese trámite o servicio ya no está en proceso"));
	}

	@Test
	void archivosParaEntregar() throws Exception {
		String proceso = convertir(paola, entradaTramite("{\"estado\":\"pendiente\"}")).get("id").asString();
		MockMultipartHttpServletRequestBuilder subir = multipart("/api/v1/procesos/" + proceso + "/archivos");
		subir.file(archivo("NIT de María.pdf", PDF));
		JsonNode subido = leer(mvc.perform(subir.header("Authorization", "Bearer " + paola))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$[0].por").value("Paola")));
		String id = subido.get(0).get("id").asString();
		mvc.perform(con(carlos, get("/api/v1/procesos")))
				.andExpect(jsonPath("$[0].archivosEntrega[0].nombre").value("NIT de María.pdf"));
		mvc.perform(con(carlos, get("/api/v1/archivos/" + id))).andExpect(status().isOk());
		mvc.perform(con(oscar, get("/api/v1/archivos/" + id))).andExpect(status().isForbidden());

		MockMultipartHttpServletRequestBuilder muchos = multipart("/api/v1/procesos/" + proceso + "/archivos");
		for (int i = 0; i < 10; i++) {
			muchos.file(archivo("a" + i + ".pdf", PDF));
		}
		mvc.perform(muchos.header("Authorization", "Bearer " + paola))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Máximo 10 archivos por trámite o servicio"));
		mvc.perform(con(paola, delete("/api/v1/procesos/" + proceso + "/archivos/" + id))).andExpect(status().isNoContent());
		mvc.perform(con(paola, get("/api/v1/archivos/" + id))).andExpect(status().isNotFound());
	}

	@Test
	void laTarjetaSatSeGuardaCifrada() throws Exception {
		String proceso = convertir(paola, entradaTramite("{\"estado\":\"pendiente\"}")).get("id").asString();
		String tarjeta = "{\"nombre\":\"María López\",\"nit\":\"1234567-k\",\"contrasenaAgencia\":\"Clave#2026\","
				+ "\"correo\":\"maria@gmail.com\",\"contrasenaCorreo\":\"Correo#2026\"}";
		mvc.perform(conJson(paola, post("/api/v1/procesos/" + proceso + "/tarjeta"), tarjeta))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.nit").value("1234567-K"))
				.andExpect(jsonPath("$.por").value("Paola"));
		assertThat(jdbc.queryForObject("SELECT tarjeta_sat FROM proceso", String.class)).startsWith("v1:")
				.doesNotContain("1234567").doesNotContain("Clave");
		// La entrega el mostrador: la ve para imprimirla.
		mvc.perform(con(carlos, get("/api/v1/procesos")))
				.andExpect(jsonPath("$[0].tarjetaSat.contrasenaAgencia").value("Clave#2026"));
		mvc.perform(conJson(paola, post("/api/v1/procesos/" + proceso + "/tarjeta"), tarjeta.replace("1234567-k", "12AB")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Revisa el NIT (números y, al final, un número o K)"));
		mvc.perform(con(paola, delete("/api/v1/procesos/" + proceso + "/tarjeta"))).andExpect(status().isNoContent());
		mvc.perform(con(paola, get("/api/v1/procesos"))).andExpect(jsonPath("$[0].tarjetaSat").doesNotExist());

		String servicioProceso = convertir(oscar, servicio("")).get("id").asString();
		mvc.perform(conJson(paola, post("/api/v1/procesos/" + servicioProceso + "/tarjeta"), tarjeta))
				.andExpect(status().isNotFound());
	}

	// ─── Borrado a los 30 días ───

	@Test
	void losDocumentosSeBorranTreintaDiasDespues() throws Exception {
		String vieja = entradaTramite("{\"estado\":\"pendiente\"}");
		String reciente = entradaTramite("{\"estado\":\"pendiente\"}");
		mvc.perform(con(paola, post("/api/v1/entradas/" + vieja + "/descartar")));
		mvc.perform(con(paola, post("/api/v1/entradas/" + reciente + "/descartar")));
		jdbc.update("UPDATE entrada SET descartada_fecha = now() - interval '31 days' WHERE id = ?::uuid", vieja);
		jdbc.update("UPDATE entrada SET descartada_fecha = now() - interval '29 days' WHERE id = ?::uuid", reciente);

		assertThat(procesoService.borrarDocumentosVencidos()).isEqualTo(1);
		UUID archivoViejo = jdbc.queryForObject("SELECT id FROM archivo WHERE entrada_id = ?::uuid", UUID.class, vieja);
		mvc.perform(con(paola, get("/api/v1/archivos/" + archivoViejo)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Ese archivo ya se borró: pasaron 30 días desde que se entregó"));
		assertThat(jdbc.queryForObject("SELECT datos_cliente FROM entrada WHERE id = ?::uuid", String.class, vieja)).isNull();
		mvc.perform(con(paola, get("/api/v1/historial")))
				.andExpect(jsonPath("$.descartadas[1].archivos[0].borrado").value(true))
				.andExpect(jsonPath("$.descartadas[0].datosCliente").value("correo: maria@gmail.com"));
		assertThat(procesoService.borrarDocumentosVencidos()).isZero();
	}
}
