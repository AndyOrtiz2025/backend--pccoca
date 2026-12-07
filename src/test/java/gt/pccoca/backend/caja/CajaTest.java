package gt.pccoca.backend.caja;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import gt.pccoca.backend.productos.PruebaProductos;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class CajaTest extends PruebaProductos {

	private static final LocalDate HOY = LocalDate.now(HoraGuatemala.ZONA);
	private static final String DIA = "/api/v1/caja/dias/" + HOY;
	private static final String MES = YearMonth.from(HOY).toString();

	private String carlos;
	private String ana;
	private UUID cuaderno;

	@BeforeEach
	void prepararVentas() throws Exception {
		carlos = entrar("carlos");
		ana = entrar("ana");
		cuaderno = crearOk(paola, simple("LIB-0001", "Cuaderno", 20));
		vender(carlos, 2);
		vender(ana, 1);
	}

	private void vender(String token, int cantidad) throws Exception {
		mvc.perform(conJson(token, post("/api/v1/ventas"), """
				{"lineas":[{"productoId":"%s","tipo":"venta","presentacion":"unidad","cantidad":%d}]}
				""".formatted(cuaderno, cantidad))).andExpect(status().isOk());
	}

	private JsonNode dia() throws Exception {
		return leer(mvc.perform(con(paola, get(DIA))).andExpect(status().isOk()));
	}

	@Test
	void elDiaMuestraLoRegistradoYCadaEmpleado() throws Exception {
		JsonNode d = dia();
		assertThat(d.get("sistema").get("ventasPaola").asDouble()).isEqualTo(36.0);
		assertThat(d.get("sistema").get("ventasOscar").asDouble()).isZero();
		assertThat(d.get("sistema").get("total").asDouble()).isEqualTo(36.0);
		assertThat(d.get("porEmpleado").get(0).get("nombre").asString()).isEqualTo("Carlos");
		assertThat(d.get("porEmpleado").get(0).get("ventas").asDouble()).isEqualTo(24.0);
		assertThat(d.get("porEmpleado").get(1).get("total").asDouble()).isEqualTo(12.0);
		assertThat(d.has("cuadre")).isFalse();

		// El top 10 del mes del dashboard.
		mvc.perform(con(paola, get("/api/v1/dashboard")))
				.andExpect(jsonPath("$.topMes[0].nombre").value("Cuaderno"))
				.andExpect(jsonPath("$.topMes[0].cantidad").value(3))
				.andExpect(jsonPath("$.topMes[0].total").value(36.0));
		mvc.perform(con(oscar, get("/api/v1/dashboard"))).andExpect(jsonPath("$.topMes").isEmpty());
	}

	@Test
	void externosTransferenciasYCuadre() throws Exception {
		// Había Q 436 en caja (con Q 100 de sencillo): faltan Q 300 por explicar → impresiones.
		JsonNode d = leer(mvc.perform(conJson(paola, post(DIA + "/externos"),
				"{\"concepto\":\"Impresiones\",\"monto\":300}")).andExpect(status().isOk()));
		assertThat(d.get("totalExternos").asDouble()).isEqualTo(300.0);
		assertThat(d.get("externos").get(0).get("registradoPor").asString()).isEqualTo("Paola");
		String externo = d.get("externos").get(0).get("id").asString();

		mvc.perform(conJson(paola, post(DIA + "/cuadre"), "{\"fondo\":100,\"contado\":436}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.cuadre.esperado").value(436.0))
				.andExpect(jsonPath("$.cuadre.diferencia").value(0.0))
				.andExpect(jsonPath("$.cuadre.por").value("Paola"));
		// Corrige: Q 20 entraron por transferencia y en caja solo hay Q 400 → faltan Q 16.
		mvc.perform(conJson(paola, post(DIA + "/cuadre"),
				"{\"fondo\":100,\"contado\":400,\"transferencias\":20,\"nota\":\"Revisar con Ana\"}"))
				.andExpect(jsonPath("$.cuadre.esperado").value(416.0))
				.andExpect(jsonPath("$.cuadre.diferencia").value(-16.0))
				.andExpect(jsonPath("$.fondoSugerido").value(100.0));

		mvc.perform(con(paola, delete(DIA + "/externos/" + externo))).andExpect(status().isOk())
				.andExpect(jsonPath("$.totalExternos").value(0.0));
		mvc.perform(con(paola, delete(DIA + "/externos/" + externo))).andExpect(status().isNotFound());

		mvc.perform(con(paola, get("/api/v1/caja/meses/" + MES)))
				.andExpect(jsonPath("$.dias.length()").value(1))
				.andExpect(jsonPath("$.dias[0].cuadrado").value(true))
				.andExpect(jsonPath("$.totales.ventasPaola").value(36.0))
				.andExpect(jsonPath("$.faltantes").value(16.0))
				.andExpect(jsonPath("$.diasSinCuadre").value(0))
				.andExpect(jsonPath("$.porEmpleado[0].nombre").value("Carlos"));
	}

	@Test
	void adelantosDeGastosYSalidasDeCaja() throws Exception {
		mvc.perform(conJson(paola, patch("/api/v1/gastos/fijo-alquiler"),
				"{\"mes\":\"" + MES + "\",\"nombre\":\"Alquiler\",\"monto\":2000,\"fijo\":true}"))
				.andExpect(status().isNoContent());
		JsonNode items = leer(mvc.perform(con(paola, get("/api/v1/reportes/" + MES)))).get("gastos").get("items");
		String alquiler = null;
		for (JsonNode i : items) {
			if (i.get("nombre").asString().equals("Alquiler")) {
				alquiler = i.get("id").asString();
			}
		}
		String url = "/api/v1/gastos/" + alquiler + "/adelantos";
		mvc.perform(conJson(paola, post(url), "{\"mes\":\"" + MES + "\",\"monto\":1000,\"deCaja\":true}"))
				.andExpect(status().isNoContent());
		mvc.perform(conJson(paola, post(url), "{\"mes\":\"" + MES + "\",\"monto\":500}"))
				.andExpect(status().isNoContent());
		mvc.perform(conJson(paola, post(url), "{\"mes\":\"" + MES + "\",\"monto\":600}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Con este adelanto pasa del total: quedan Q 500.00"));
		mvc.perform(conJson(paola, patch("/api/v1/gastos/" + alquiler),
				"{\"mes\":\"" + MES + "\",\"nombre\":\"Alquiler\",\"monto\":1000,\"fijo\":true}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Ya se adelantaron Q 1500.00: el total no puede ser menor"));

		JsonNode gastos = leer(mvc.perform(con(paola, get("/api/v1/reportes/" + MES)))).get("gastos");
		assertThat(gastos.get("adelantado").asDouble()).isEqualTo(1500.0);
		assertThat(gastos.get("pendiente").asDouble()).isEqualTo(500.0);
		// Solo el de Q 1000 salió de la caja: el cuadre lo descuenta.
		JsonNode d = dia();
		assertThat(d.get("totalSalidas").asDouble()).isEqualTo(1000.0);
		assertThat(d.get("salidas").get(0).get("concepto").asString()).isEqualTo("Adelanto: Alquiler");

		JsonNode alq = null;
		for (JsonNode i : gastos.get("items")) {
			if (i.get("nombre").asString().equals("Alquiler")) {
				alq = i;
			}
		}
		String adelanto = alq.get("adelantos").get(0).get("id").asString();
		mvc.perform(con(paola, delete(url + "/" + adelanto).param("mes", MES))).andExpect(status().isNoContent());
		assertThat(dia().get("totalSalidas").asDouble()).isZero();
	}

	@Test
	void soloPaolaYNoDiasFuturos() throws Exception {
		mvc.perform(con(oscar, get(DIA))).andExpect(status().isForbidden());
		mvc.perform(con(carlos, get(DIA))).andExpect(status().isForbidden());
		mvc.perform(con(paola, get("/api/v1/caja/dias/" + HOY.plusDays(1)))).andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Ese día todavía no llega"));
		mvc.perform(con(paola, get("/api/v1/caja/dias/ayer"))).andExpect(status().isBadRequest());
		mvc.perform(conJson(paola, post(DIA + "/externos"), "{\"concepto\":\"Copias\",\"monto\":0}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("El monto debe ser mayor que cero"));
		mvc.perform(conJson(paola, post(DIA + "/cuadre"), "{\"fondo\":100}")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Escribe cuánto efectivo hay"));
		// En el reporte, lo cobrado de Pendientes y lo externo del negocio (solo Paola).
		mvc.perform(con(paola, get("/api/v1/reportes/" + MES))).andExpect(jsonPath("$.cobradoPendientes").value(0))
				.andExpect(jsonPath("$.externos.total").value(0));
		mvc.perform(con(oscar, get("/api/v1/reportes/" + MES))).andExpect(jsonPath("$.externos").doesNotExist());
	}
}
