package gt.pccoca.backend.procesos;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import gt.pccoca.backend.PruebaApi;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Trámites que Paola hace por su cuenta: en el cierre de caja o para que el mostrador los entregue. */
class TramitePaolaTest extends PruebaApi {

	private static final String RUTA = "/api/v1/tramites-de-paola";
	private static final LocalDate HOY = LocalDate.now(HoraGuatemala.ZONA);
	private static final String DIA = "/api/v1/caja/dias/" + HOY;

	private String paola;
	private String carlos;

	@BeforeEach
	void entrarTodos() throws Exception {
		paola = entrar("paola");
		carlos = entrar("carlos");
	}

	private String crear(String cuerpo) throws Exception {
		return leer(mvc.perform(conJson(paola, post(RUTA), cuerpo)).andExpect(status().isCreated())).get("id")
				.asString();
	}

	@Test
	void enElCierreDeCajaCuentanLosQueYaPagaron() throws Exception {
		crear("{\"nombre\":\"Constancia de RTU\",\"monto\":50,\"modo\":\"entregado\",\"medio\":\"caja\"}");
		crear("""
				{"cliente":{"nombre":"Rosa Pérez"},"nombre":"Declaración mensual","monto":30,"modo":"entregado",
				"medio":"transferencia","dia":"%s"}
				""".formatted(HOY));

		mvc.perform(con(paola, get(DIA))).andExpect(status().isOk())
				.andExpect(jsonPath("$.sistema.tramites").value(80.0))
				.andExpect(jsonPath("$.sistema.transferencias").value(30.0))
				.andExpect(jsonPath("$.sistema.cantidades.tramites").value(2))
				.andExpect(jsonPath("$.dePaola.length()").value(2))
				.andExpect(jsonPath("$.dePaola[?(@.medio == 'transferencia')].cliente").value("Rosa Pérez"))
				.andExpect(jsonPath("$.dePaola[?(@.medio == 'caja')].cliente").value("Sin nombre"))
				.andExpect(jsonPath("$.porEmpleado[0].nombre").value("Paola"));
		// Lo de la transferencia no está en la caja: con Q 50 contados, cuadra exacto.
		mvc.perform(conJson(paola, post(DIA + "/cuadre"), "{\"fondo\":0,\"contado\":50}"))
				.andExpect(jsonPath("$.cuadre.esperado").value(50.0))
				.andExpect(jsonPath("$.cuadre.diferencia").value(0.0));
		mvc.perform(con(paola, get("/api/v1/dashboard")))
				.andExpect(jsonPath("$.resumen.entregados.length()").value(2));
	}

	@Test
	void elMostradorLoEntregaYCobraLoQueFalta() throws Exception {
		String id = crear("""
				{"cliente":{"nombre":"Juan López","telefono":"5412-8890"},"nombre":"Inscripción RTU","monto":100,
				"modo":"mostrador","anticipo":20,"medioAnticipo":"transferencia"}
				""");
		mvc.perform(con(carlos, get("/api/v1/procesos")))
				.andExpect(jsonPath("$[0].id").value(id))
				.andExpect(jsonPath("$[0].estado").value("listo"))
				.andExpect(jsonPath("$[0].cobro.total").value(100.0))
				.andExpect(jsonPath("$[0].cobro.anticipo").value(20.0));
		// Mientras no se entrega, no cuenta en la caja.
		mvc.perform(con(paola, get(DIA))).andExpect(jsonPath("$.sistema.tramites").value(0.0));

		mvc.perform(con(carlos, post("/api/v1/procesos/" + id + "/entregar"))).andExpect(status().isNoContent());
		mvc.perform(con(paola, get(DIA)))
				.andExpect(jsonPath("$.sistema.tramites").value(100.0))
				.andExpect(jsonPath("$.sistema.transferencias").value(20.0))
				.andExpect(jsonPath("$.dePaola").isEmpty())
				.andExpect(jsonPath("$.porEmpleado[0].nombre").value("Carlos"));
		// Lo entregó el mostrador: no se puede quitar desde la caja.
		mvc.perform(con(paola, delete(RUTA + "/" + id))).andExpect(status().isConflict());
	}

	@Test
	void quitarElQueSeAnotoPorError() throws Exception {
		String id = crear("{\"nombre\":\"Copia de DPI\",\"monto\":5,\"modo\":\"entregado\",\"medio\":\"caja\"}");
		mvc.perform(con(paola, delete(RUTA + "/" + id))).andExpect(status().isNoContent());
		mvc.perform(con(paola, get(DIA))).andExpect(jsonPath("$.dePaola").isEmpty())
				.andExpect(jsonPath("$.sistema.tramites").value(0.0));
		mvc.perform(con(paola, delete(RUTA + "/" + id))).andExpect(status().isNotFound());
	}

	@Test
	void revisaLoQueEscribeYSoloPaola() throws Exception {
		mvc.perform(conJson(paola, post(RUTA), "{\"monto\":5,\"modo\":\"entregado\",\"medio\":\"caja\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Escribe qué trámite fue"));
		mvc.perform(conJson(paola, post(RUTA), "{\"nombre\":\"RTU\",\"monto\":5,\"modo\":\"otro\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Elige si ya lo entregaste o si lo entrega el mostrador"));
		mvc.perform(conJson(paola, post(RUTA), "{\"nombre\":\"RTU\",\"monto\":5,\"modo\":\"entregado\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Elige si pagó en el local o por transferencia"));
		mvc.perform(conJson(paola, post(RUTA),
				"{\"nombre\":\"RTU\",\"monto\":5,\"modo\":\"mostrador\",\"anticipo\":6,\"medioAnticipo\":\"caja\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Lo que ya pagó no puede ser más que el total"));
		mvc.perform(conJson(paola, post(RUTA), """
				{"nombre":"RTU","monto":5,"modo":"entregado","medio":"caja","dia":"%s"}
				""".formatted(HOY.plusDays(1)))).andExpect(status().isConflict());
		String cuerpo = "{\"nombre\":\"RTU\",\"monto\":5,\"modo\":\"entregado\",\"medio\":\"caja\"}";
		mvc.perform(conJson(entrar("oscar"), post(RUTA), cuerpo)).andExpect(status().isForbidden());
		mvc.perform(conJson(carlos, post(RUTA), cuerpo)).andExpect(status().isForbidden());
	}

	// ─── Pagará después: lo que falta va a Pendientes ───

	@Test
	void entregarYQueLoDemasLoPagueDespues() throws Exception {
		String id = crear("""
				{"cliente":{"nombre":"Juan Pérez"},"nombre":"Actualización de NIT","monto":100,"modo":"mostrador",
				"anticipo":30,"medioAnticipo":"caja","pagaraDespues":true}
				""");
		mvc.perform(con(carlos, get("/api/v1/procesos")))
				.andExpect(jsonPath("$[0].notas[0].texto").value("El cliente pagará después: al entregarlo, elige \"Pagará después\""));
		// Paga Q 20 ahora; quedan Q 50 en Pendientes, en una cuenta nueva con su nombre.
		mvc.perform(conJson(carlos, post("/api/v1/procesos/" + id + "/entregar"),
				"{\"pagaraDespues\":true,\"pagaAhora\":20,\"nuevaCuenta\":\"Juan Pérez\"}"))
				.andExpect(status().isNoContent());
		String cuenta = leer(mvc.perform(con(carlos, get("/api/v1/cuentas")))).get(0).get("cuenta").get("id").asString();
		mvc.perform(con(carlos, get("/api/v1/cuentas/" + cuenta)))
				.andExpect(jsonPath("$.cargos[0].descripcion").value("Trámite: Actualización de NIT"))
				.andExpect(jsonPath("$.cargos[0].precioUnitario").value(50.0));
		// La caja cuenta solo lo que entró al entregar (30 que dejó + 20 de hoy).
		mvc.perform(con(paola, get(DIA))).andExpect(jsonPath("$.sistema.tramites").value(50.0));
		mvc.perform(con(paola, get("/api/v1/dashboard")))
				.andExpect(jsonPath("$.resumen.entregados[0].cobrado").value(50.0))
				.andExpect(jsonPath("$.resumen.entregados[0].fiado").value(50.0));
		String mes = HOY.toString().substring(0, 7);
		mvc.perform(con(paola, get("/api/v1/reportes/" + mes))).andExpect(jsonPath("$.servicios.monto").value(50.0));

		// Cuando paga, entra a la caja como abono y al reporte como trámite (una sola vez).
		mvc.perform(conJson(carlos, post("/api/v1/cuentas/" + cuenta + "/abonos"), "{\"monto\":50}")
				.header("Idempotency-Key", "abono-tramite-1")).andExpect(status().isOk());
		mvc.perform(con(paola, get(DIA))).andExpect(jsonPath("$.sistema.tramites").value(50.0))
				.andExpect(jsonPath("$.sistema.abonos").value(50.0));
		mvc.perform(con(paola, get("/api/v1/reportes/" + mes))).andExpect(jsonPath("$.servicios.monto").value(100.0));
	}

	@Test
	void pagaraDespuesUsaLaCuentaQueYaTieneYRevisaLoQuePaga() throws Exception {
		String cuenta = leer(mvc.perform(conJson(carlos, post("/api/v1/cuentas"),
				"{\"nombre\":\"Rosa López\",\"grupo\":\"individual\"}"))).get("id").asString();
		String id = crear("{\"nombre\":\"RTU\",\"monto\":40,\"modo\":\"mostrador\"}");
		String ruta = "/api/v1/procesos/" + id + "/entregar";
		mvc.perform(conJson(carlos, post(ruta), "{\"pagaraDespues\":true,\"pagaAhora\":40,\"cuentaId\":\"" + cuenta + "\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Si paga todo ahora, elige Pagó todo"));
		mvc.perform(conJson(carlos, post(ruta), "{\"pagaraDespues\":true}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Elige o escribe el cliente de Pendientes"));
		// "rosa lopez" sin tilde: usa la cuenta que ya existe.
		mvc.perform(conJson(carlos, post(ruta), "{\"pagaraDespues\":true,\"nuevaCuenta\":\"rosa lopez\"}"))
				.andExpect(status().isNoContent());
		mvc.perform(con(carlos, get("/api/v1/cuentas"))).andExpect(jsonPath("$.length()").value(1));
		mvc.perform(con(carlos, get("/api/v1/cuentas/" + cuenta)))
				.andExpect(jsonPath("$.cargos[0].precioUnitario").value(40.0));
		mvc.perform(con(paola, get(DIA))).andExpect(jsonPath("$.sistema.tramites").value(0.0));
	}
}
