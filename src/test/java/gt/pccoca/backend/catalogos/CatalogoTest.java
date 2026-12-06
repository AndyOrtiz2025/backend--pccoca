package gt.pccoca.backend.catalogos;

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

class CatalogoTest extends PruebaApi {

	private String paola;
	private String oscar;
	private String carlos;

	@BeforeEach
	void entrarTodos() throws Exception {
		paola = entrar("paola");
		oscar = entrar("oscar");
		carlos = entrar("carlos");
	}

	private String modulo(String nombre) throws Exception {
		return leer(mvc.perform(conJson(paola, post("/api/v1/tramites/modulos"), "{\"nombre\":\"" + nombre + "\"}"))
				.andExpect(status().isCreated())).get("id").asString();
	}

	private static String tramite(String modulo, String nombre, String precio) {
		return "{\"moduloId\":\"" + modulo + "\",\"nombre\":\"" + nombre + "\",\"requisitos\":[\"DPI escaneado\","
				+ "\"Recibo de luz\"],\"precio\":" + precio + ",\"tarjetaSat\":true}";
	}

	private String crearTramite(String cuerpo) throws Exception {
		return leer(mvc.perform(conJson(paola, post("/api/v1/tramites"), cuerpo)).andExpect(status().isCreated()))
				.get("id").asString();
	}

	// ─── Módulos ───

	@Test
	void modulosEnOrdenSinNombresRepetidos() throws Exception {
		String sat = modulo("SAT");
		String cgc = modulo("CGC");
		String renap = modulo("RENAP");
		mvc.perform(conJson(paola, post("/api/v1/tramites/modulos"), "{\"nombre\":\" sat \"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Ya existe el módulo \"SAT\""));
		mvc.perform(conJson(paola, patch("/api/v1/tramites/modulos/" + renap), "{\"mover\":\"izquierda\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.orden").value(2));
		mvc.perform(conJson(paola, patch("/api/v1/tramites/modulos/" + sat), "{\"mover\":\"izquierda\"}"))
				.andExpect(jsonPath("$.orden").value(1));
		mvc.perform(conJson(paola, patch("/api/v1/tramites/modulos/" + cgc), "{\"nombre\":\"Contraloría\"}"))
				.andExpect(jsonPath("$.nombre").value("Contraloría"));
		mvc.perform(con(carlos, get("/api/v1/tramites/modulos")))
				.andExpect(jsonPath("$[*].nombre", org.hamcrest.Matchers.contains("SAT", "RENAP", "Contraloría")));
	}

	@Test
	void unModuloSoloSeEliminaVacio() throws Exception {
		String sat = modulo("SAT");
		String otros = modulo("Otros");
		String id = crearTramite(tramite(sat, "NIT por primera vez", "{\"tipo\":\"fijo\",\"monto\":80}"));
		mvc.perform(conJson(paola, post("/api/v1/tramites/" + id + "/activo"), "{\"activo\":false}"))
				.andExpect(status().isNoContent());
		mvc.perform(con(paola, delete("/api/v1/tramites/modulos/" + sat)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Tiene 1 trámite: pásalos a otro módulo antes de eliminarlo"));
		mvc.perform(con(paola, delete("/api/v1/tramites/modulos/" + otros))).andExpect(status().isNoContent());
		mvc.perform(conJson(paola, patch("/api/v1/tramites/" + id), tramite(sat, "NIT por primera vez",
				"{\"tipo\":\"fijo\",\"monto\":80}").replace("\"tarjetaSat\":true", "\"tarjetaSat\":false")))
				.andExpect(status().isOk());
		jdbc.update("DELETE FROM tramite_requisito");
		jdbc.update("DELETE FROM tramite");
		mvc.perform(con(paola, delete("/api/v1/tramites/modulos/" + sat)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Debe quedar al menos un módulo"));
	}

	// ─── Trámites ───

	@Test
	void elEmpleadoVeSoloLosActivos() throws Exception {
		String sat = modulo("SAT");
		String nit = crearTramite(tramite(sat, "NIT por primera vez", "{\"tipo\":\"fijo\",\"monto\":80}"));
		crearTramite(tramite(sat, "Traspaso de vehículo", "{\"tipo\":\"rango\",\"monto\":100,\"montoMax\":250}")
				.replace("\"tarjetaSat\":true", "\"nota\":\"Según vehículo\""));
		crearTramite(tramite(sat, "Constancia", "{\"tipo\":\"pendiente\"}"));
		mvc.perform(conJson(paola, post("/api/v1/tramites/" + nit + "/activo"), "{\"activo\":false}"));

		mvc.perform(con(carlos, get("/api/v1/tramites")))
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].nombre").value("Constancia"))
				.andExpect(jsonPath("$[0].precio.monto").isEmpty())
				.andExpect(jsonPath("$[0].precio.montoMax").doesNotExist())
				.andExpect(jsonPath("$[1].precio.monto").value(100.0))
				.andExpect(jsonPath("$[1].precio.montoMax").value(250.0))
				.andExpect(jsonPath("$[1].precio.nota").value("Según vehículo"))
				.andExpect(jsonPath("$[1].tarjetaSat").doesNotExist())
				.andExpect(jsonPath("$[1].cambios").doesNotExist());
		mvc.perform(con(paola, get("/api/v1/tramites/admin")))
				.andExpect(jsonPath("$.length()").value(3))
				.andExpect(jsonPath("$[1].nombre").value("NIT por primera vez"))
				.andExpect(jsonPath("$[1].activo").value(false))
				.andExpect(jsonPath("$[1].tarjetaSat").value(true))
				.andExpect(jsonPath("$[1].requisitos[1]").value("Recibo de luz"));
	}

	@Test
	void cadaCambioDePrecioQuedaGuardado() throws Exception {
		String sat = modulo("SAT");
		String id = crearTramite(tramite(sat, "Constancia", "{\"tipo\":\"pendiente\"}"));
		mvc.perform(conJson(paola, patch("/api/v1/tramites/" + id), tramite(sat, "Constancia", "{\"tipo\":\"fijo\",\"monto\":50}")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.precio.monto").value(50.0));
		// Solo la nota también cuenta como cambio; editar sin cambiar el precio, no.
		String conNota = tramite(sat, "Constancia", "{\"tipo\":\"fijo\",\"monto\":50}")
				.replace("\"tarjetaSat\":true", "\"nota\":\"Q 35 si es solo ratificación\"");
		mvc.perform(conJson(paola, patch("/api/v1/tramites/" + id), conNota)).andExpect(status().isOk());
		mvc.perform(conJson(paola, patch("/api/v1/tramites/" + id), conNota.replace("Constancia", "Constancia de NIT")))
				.andExpect(status().isOk());

		mvc.perform(con(paola, get("/api/v1/tramites/admin")))
				.andExpect(jsonPath("$[0].cambios.length()").value(2))
				.andExpect(jsonPath("$[0].cambios[0].antes.monto").value(50.0))
				.andExpect(jsonPath("$[0].cambios[0].ahora.nota").value("Q 35 si es solo ratificación"))
				.andExpect(jsonPath("$[0].cambios[1].antes.monto").isEmpty())
				.andExpect(jsonPath("$[0].cambios[1].ahora.monto").value(50.0))
				.andExpect(jsonPath("$[0].cambios[1].por").value("Paola"));
	}

	@Test
	void reglasDelTramite() throws Exception {
		String sat = modulo("SAT");
		String renap = modulo("RENAP");
		crearTramite(tramite(sat, "NIT por primera vez", "{\"tipo\":\"fijo\",\"monto\":80}"));
		mvc.perform(conJson(paola, post("/api/v1/tramites"), tramite(sat, "nit  POR primera vez", "{\"tipo\":\"fijo\",\"monto\":80}")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Ya existe \"NIT por primera vez\" en ese módulo"));
		// En otro módulo sí se puede.
		crearTramite(tramite(renap, "NIT por primera vez", "{\"tipo\":\"fijo\",\"monto\":80}"));
		mvc.perform(conJson(paola, post("/api/v1/tramites"), tramite(sat, "Otro", "{\"tipo\":\"rango\",\"monto\":100,\"montoMax\":90}")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("El máximo debe ser mayor al mínimo"));
		mvc.perform(conJson(paola, post("/api/v1/tramites"), tramite(sat, "Otro", "{\"tipo\":\"fijo\",\"monto\":80.001}")))
				.andExpect(jsonPath("$.message").value("Máximo 2 decimales"));
		mvc.perform(conJson(paola, post("/api/v1/tramites"), tramite(sat, "Otro", "{\"tipo\":\"fijo\",\"monto\":5}")
				.replace("\"Recibo de luz\"", "\"dpi escaneado\"")))
				.andExpect(jsonPath("$.message").value("Hay un requisito repetido"));
		mvc.perform(conJson(paola, post("/api/v1/tramites"), tramite("x", "Otro", "{\"tipo\":\"fijo\",\"monto\":5}")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Ese módulo ya no existe"));
		mvc.perform(conJson(oscar, post("/api/v1/tramites"), tramite(sat, "Otro", "{\"tipo\":\"fijo\",\"monto\":5}")))
				.andExpect(status().isForbidden());
		mvc.perform(con(carlos, get("/api/v1/tramites/admin"))).andExpect(status().isForbidden());
	}

	// ─── Servicios ───

	private static final String OFFICE = """
			{"nombre":"Activación de Microsoft Office","descripcion":"Licencia por tiempo","icono":"key-round",
			 "precio":{"tipo":"pendiente"},"opciones":[{"nombre":"6 meses","precio":150},{"nombre":"1 año","precio":250}]}
			""";

	@Test
	void unServicioConOpcionesConservaSusIdsAlEditar() throws Exception {
		var creado = leer(mvc.perform(conJson(oscar, post("/api/v1/servicios"), OFFICE))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.precio.monto").value(150.0))
				.andExpect(jsonPath("$.precio.montoMax").value(250.0))
				.andExpect(jsonPath("$.opciones[0].id").exists()));
		String id = creado.get("id").asString();
		String seisMeses = creado.get("opciones").get(0).get("id").asString();

		mvc.perform(conJson(oscar, patch("/api/v1/servicios/" + id), OFFICE.replace("150", "175")
				.replace("{\"nombre\":\"1 año\",\"precio\":250}", "{\"nombre\":\"2 años\",\"precio\":400}")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.opciones.length()").value(2))
				.andExpect(jsonPath("$.opciones[0].id").value(seisMeses))
				.andExpect(jsonPath("$.opciones[0].precio").value(175.0))
				.andExpect(jsonPath("$.opciones[1].nombre").value("2 años"))
				.andExpect(jsonPath("$.precio.montoMax").value(400.0));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM opcion_servicio", Integer.class)).isEqualTo(2);
		mvc.perform(con(oscar, get("/api/v1/servicios/admin")))
				.andExpect(jsonPath("$[0].cambios[0].antes.monto").value(150.0))
				.andExpect(jsonPath("$[0].cambios[0].ahora.monto").value(175.0))
				.andExpect(jsonPath("$[0].cambios[0].por").value("Oscar"));
	}

	@Test
	void serviciosSegunRevisionYPermisos() throws Exception {
		String camaras = leer(mvc.perform(conJson(oscar, post("/api/v1/servicios"),
				"{\"nombre\":\"Instalación de cámaras\",\"icono\":\"cctv\",\"precio\":{\"tipo\":\"pendiente\"}}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.precio.monto").isEmpty())
				.andExpect(jsonPath("$.descripcion").isEmpty())
				.andExpect(jsonPath("$.opciones").doesNotExist())).get("id").asString();
		mvc.perform(conJson(oscar, post("/api/v1/servicios"),
				"{\"nombre\":\"instalación  de CÁMARAS\",\"icono\":\"cctv\",\"precio\":{\"tipo\":\"pendiente\"}}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Ya existe el servicio \"Instalación de cámaras\""));
		mvc.perform(conJson(oscar, post("/api/v1/servicios"),
				"{\"nombre\":\"Otro servicio\",\"icono\":\"cohete\",\"precio\":{\"tipo\":\"pendiente\"}}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Elige un ícono"));
		mvc.perform(conJson(oscar, post("/api/v1/servicios"), OFFICE.replace("1 año", "6 MESES")))
				.andExpect(jsonPath("$.message").value("Hay una opción repetida"));

		mvc.perform(con(carlos, get("/api/v1/servicios"))).andExpect(jsonPath("$.length()").value(1));
		mvc.perform(conJson(oscar, post("/api/v1/servicios/" + camaras + "/activo"), "{\"activo\":false}"))
				.andExpect(status().isNoContent());
		mvc.perform(con(carlos, get("/api/v1/servicios"))).andExpect(jsonPath("$").isEmpty());
		mvc.perform(con(oscar, get("/api/v1/servicios/admin"))).andExpect(jsonPath("$[0].activo").value(false));
		mvc.perform(con(paola, get("/api/v1/servicios"))).andExpect(status().isForbidden());
		mvc.perform(conJson(carlos, post("/api/v1/servicios"), OFFICE)).andExpect(status().isForbidden());
		mvc.perform(con(paola, get("/api/v1/servicios/admin"))).andExpect(status().isForbidden());
	}
}
