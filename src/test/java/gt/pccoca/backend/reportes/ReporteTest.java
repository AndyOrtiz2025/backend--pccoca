package gt.pccoca.backend.reportes;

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

class ReporteTest extends PruebaProductos {

	private static final LocalDate HOY = LocalDate.now(HoraGuatemala.ZONA);
	private static final String MES = YearMonth.from(HOY).toString();
	private static final String ANTERIOR = YearMonth.from(HOY).minusMonths(1).toString();

	private String carlos;

	@BeforeEach
	void entrarEmpleado() throws Exception {
		carlos = entrar("carlos");
	}

	private JsonNode reporte(String token, String mes) throws Exception {
		return leer(mvc.perform(con(token, get("/api/v1/reportes/" + mes))).andExpect(status().isOk()));
	}

	private static String gasto(String mes, String nombre, String monto, boolean fijo) {
		return "{\"mes\":\"" + mes + "\",\"nombre\":\"" + nombre + "\",\"monto\":" + monto + ",\"fijo\":" + fijo + "}";
	}

	private String idDe(JsonNode items, String nombre) {
		for (JsonNode i : items) {
			if (i.get("nombre").asString().equals(nombre)) {
				return i.get("id").asString();
			}
		}
		throw new AssertionError("No está " + nombre);
	}

	@Test
	void ventasConValeMermasYPorEmpleado() throws Exception {
		UUID cuaderno = crearOk(paola, simple("LIB-0001", "Cuaderno", 10));
		mvc.perform(conJson(carlos, post("/api/v1/ventas"), """
				{"lineas":[{"productoId":"%s","tipo":"venta","presentacion":"unidad","cantidad":3},
				  {"productoId":"%s","tipo":"merma","presentacion":"unidad","cantidad":1,"motivo":"Mojado"}],
				 "vale":{"monto":6,"autorizo":"Paola","motivo":"Cliente frecuente"}}
				""".formatted(cuaderno, cuaderno))).andExpect(status().isOk());
		mvc.perform(conJson(carlos, post("/api/v1/ventas"), """
				{"lineas":[{"productoId":"%s","tipo":"venta","presentacion":"unidad","cantidad":1}]}
				""".formatted(cuaderno))).andExpect(status().isOk());

		JsonNode r = reporte(paola, MES);
		assertThat(r.get("lineas").get(0).get("linea").asString()).isEqualTo("Librería");
		assertThat(r.get("lineas").get(0).get("monto").asDouble()).isEqualTo(42.0);
		assertThat(r.get("lineas").get(1).get("linea").asString()).isEqualTo("Productos Varios");
		assertThat(r.get("costoVendido").asDouble()).isEqualTo(30.0);
		assertThat(r.get("gananciaProductos").asDouble()).isEqualTo(12.0);
		assertThat(r.get("lineasSinCosto").asInt()).isZero();
		assertThat(r.get("servicios").get("etiqueta").asString()).isEqualTo("Trámites");
		assertThat(r.get("descuentos").get("total").asDouble()).isEqualTo(6.0);
		assertThat(r.get("descuentos").get("porAutorizo").get("Paola").asDouble()).isEqualTo(6.0);
		assertThat(r.get("descuentos").get("lista").get(0).get("atendio").asString()).isEqualTo("Carlos");
		assertThat(r.get("mermas").get("unidades").asInt()).isEqualTo(1);
		assertThat(r.get("mermas").get("valor").asDouble()).isEqualTo(12.0);
		assertThat(r.get("mermas").get("lista").get(0).get("motivo").asString()).isEqualTo("Mojado");
		assertThat(r.get("top").get(0).get("cantidad").asInt()).isEqualTo(4);
		assertThat(r.get("sinMovimiento").isEmpty()).isTrue();
		assertThat(r.get("porEmpleado").get(0).get("nombre").asString()).isEqualTo("Carlos");
		assertThat(r.get("porEmpleado").get(0).get("total").asDouble()).isEqualTo(42.0);
		assertThat(r.get("porEmpleado").get(0).get("ventas").asInt()).isEqualTo(2);
		assertThat(r.get("dias").get("mejor").get("dia").asString()).isEqualTo(HOY.toString());
		assertThat(r.get("dias").get("flojo").get("total").asDouble()).isEqualTo(42.0);
		assertThat(r.get("gananciaNeta").asDouble()).isEqualTo(12.0);

		// Oscar no ve lo de Librería.
		JsonNode deOscar = reporte(oscar, MES);
		assertThat(deOscar.get("lineas").get(0).get("linea").asString()).isEqualTo("Tecnología");
		assertThat(deOscar.get("lineas").get(0).get("monto").asDouble()).isZero();
		assertThat(deOscar.get("porEmpleado").isEmpty()).isTrue();
		assertThat(deOscar.has("dias") && deOscar.get("dias").has("mejor")).isFalse();
		assertThat(deOscar.get("servicios").get("etiqueta").asString()).isEqualTo("Servicios técnicos");
	}

	@Test
	void gastosFijosSeCopianAlMesSiguiente() throws Exception {
		JsonNode vacio = reporte(paola, ANTERIOR).get("gastos").get("items");
		assertThat(vacio).hasSize(4);
		mvc.perform(conJson(paola, patch("/api/v1/gastos/fijo-agua"), gasto(ANTERIOR, "Agua", "50", true)))
				.andExpect(status().isNoContent());
		mvc.perform(conJson(paola, post("/api/v1/gastos"), gasto(ANTERIOR, "Reparación de la puerta", "100", false)))
				.andExpect(status().isNoContent());
		JsonNode anterior = reporte(paola, ANTERIOR);
		assertThat(anterior.get("gastos").get("items")).hasSize(5);
		assertThat(anterior.get("gastos").get("total").asDouble()).isEqualTo(150.0);
		assertThat(anterior.get("gananciaNeta").asDouble()).isEqualTo(-150.0);

		// Este mes trae los fijos del anterior con su monto; la reparación no se copia.
		JsonNode r = reporte(paola, MES);
		JsonNode items = r.get("gastos").get("items");
		assertThat(items).hasSize(4);
		assertThat(items.get(0).get("monto").asDouble()).isEqualTo(50.0);
		assertThat(r.get("anterior").get("gananciaNeta").asDouble()).isEqualTo(-150.0);

		mvc.perform(conJson(paola, patch("/api/v1/gastos/" + idDe(items, "Luz")), gasto(MES, "Luz", "300", true)))
				.andExpect(status().isNoContent());
		mvc.perform(con(paola, delete("/api/v1/gastos/" + idDe(items, "Agua")).param("mes", MES)))
				.andExpect(status().isNotFound());
		JsonNode deEsteMes = reporte(paola, MES).get("gastos").get("items");
		mvc.perform(con(paola, delete("/api/v1/gastos/" + idDe(deEsteMes, "Agua")).param("mes", MES)))
				.andExpect(status().isNoContent());
		JsonNode gastos = reporte(paola, MES).get("gastos");
		assertThat(gastos.get("items")).hasSize(3);
		assertThat(gastos.get("total").asDouble()).isEqualTo(300.0);
		// El mes anterior no cambió.
		assertThat(reporte(paola, ANTERIOR).get("gastos").get("total").asDouble()).isEqualTo(150.0);
		// Oscar tiene los suyos.
		assertThat(reporte(oscar, MES).get("gastos").get("total").asDouble()).isZero();
	}

	@Test
	void reglasDelMesYPermisos() throws Exception {
		String futuro = YearMonth.from(HOY).plusMonths(1).toString();
		mvc.perform(con(paola, get("/api/v1/reportes/" + futuro))).andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Ese mes todavía no llega"));
		mvc.perform(con(paola, get("/api/v1/reportes/2026-13"))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Mes no válido"));
		mvc.perform(conJson(paola, post("/api/v1/gastos"), gasto(MES, "X", "10", false)))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Escribe qué gasto es"));
		mvc.perform(conJson(paola, post("/api/v1/gastos"), gasto(MES, "Papel", "10.555", false)))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Máximo 2 decimales"));
		mvc.perform(conJson(paola, post("/api/v1/gastos"), gasto(MES, "Papel", "-1", false)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("El monto no puede ser negativo"));
		mvc.perform(conJson(paola, patch("/api/v1/gastos/" + UUID.randomUUID()), gasto(MES, "Papel", "1", false)))
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value("Ese gasto ya no existe"));
		mvc.perform(con(carlos, get("/api/v1/reportes/" + MES))).andExpect(status().isForbidden());
		mvc.perform(conJson(carlos, post("/api/v1/gastos"), gasto(MES, "Papel", "1", false)))
				.andExpect(status().isForbidden());
	}
}
