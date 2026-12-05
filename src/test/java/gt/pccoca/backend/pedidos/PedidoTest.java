package gt.pccoca.backend.pedidos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import gt.pccoca.backend.compras.PruebaCompras;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

class PedidoTest extends PruebaCompras {

	private UUID xela;
	private UUID cuaderno;

	@BeforeEach
	void datos() throws Exception {
		xela = crearProveedor(paola, COMPARTIDO);
		cuaderno = crearOk(paola, simple("LIB-0001", "Cuaderno", 10));
	}

	private static String pedido(UUID proveedor, String... lineas) {
		return "{\"proveedorId\":\"" + proveedor + "\",\"notas\":\"Por WhatsApp\",\"lineas\":[" + String.join(",", lineas)
				+ "]}";
	}

	private static String deProducto(UUID producto, int cantidad) {
		return "{\"productoId\":\"" + producto + "\",\"presentacion\":\"unidad\",\"cantidad\":" + cantidad + "}";
	}

	private static String nuevo(String nombre, int cantidad) {
		return "{\"nombre\":\"" + nombre + "\",\"presentacion\":\"unidad\",\"cantidad\":" + cantidad + "}";
	}

	private static String llego(String lineaId, UUID producto, int buenas, boolean noEsperar) {
		return """
				{"lineaId":"%s"%s,"presentacion":"unidad","buenas":%d,"danadas":0,"costoUnitario":7.5,"noEsperarResto":%s}
				""".formatted(lineaId, producto == null ? "" : ",\"productoId\":\"" + producto + "\"", buenas, noEsperar);
	}

	private static String revision(String... lineas) {
		return "{\"fecha\":\"" + hoy() + "\",\"factura\":\"ENV-9\",\"lineas\":[" + String.join(",", lineas) + "]}";
	}

	private JsonNode crearPedido(String token, String cuerpo) throws Exception {
		return leer(mvc.perform(conJson(token, post("/api/v1/pedidos"), cuerpo)).andExpect(status().isCreated()));
	}

	private ResultActions recibir(String id, String cuerpo) throws Exception {
		return mvc.perform(conJson(paola, post("/api/v1/pedidos/" + id + "/recibir"), cuerpo));
	}

	@Test
	void crearConProductosYUnoQueTodaviaNoTenemos() throws Exception {
		JsonNode p = crearPedido(paola, pedido(xela, deProducto(cuaderno, 50), nuevo("Goma nueva", 10)));
		assertThat(p.get("numero").asString()).isEqualTo("P-0001");
		assertThat(p.get("lineas").size()).isEqualTo(2);
		String id = p.get("id").asString();

		mvc.perform(con(paola, get("/api/v1/pedidos")))
				.andExpect(jsonPath("$[0].numero").value("P-0001"))
				.andExpect(jsonPath("$[0].proveedor").value("Importadora Xela"))
				.andExpect(jsonPath("$[0].estado").value("pendiente"))
				.andExpect(jsonPath("$[0].productos").value(2))
				.andExpect(jsonPath("$[0].porLlegar").value(2))
				.andExpect(jsonPath("$[0].creadoPor").value("Paola"));
		mvc.perform(con(paola, get("/api/v1/pedidos/" + id)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.proveedor.nombre").value("Importadora Xela"))
				.andExpect(jsonPath("$.estado").value("pendiente"))
				.andExpect(jsonPath("$.notas").value("Por WhatsApp"))
				.andExpect(jsonPath("$.lineas[0].codigo").value("LIB-0001"))
				.andExpect(jsonPath("$.lineas[0].stock").value("10 unidades"))
				.andExpect(jsonPath("$.lineas[0].costo").value(7.5))
				.andExpect(jsonPath("$.lineas[0].faltan").value(50))
				.andExpect(jsonPath("$.lineas[1].nombre").value("Goma nueva"))
				.andExpect(jsonPath("$.lineas[1].productoId").doesNotExist());
		mvc.perform(con(paola, get("/api/v1/proveedores/" + xela)))
				.andExpect(jsonPath("$.pedidosAbiertos[0].numero").value("P-0001"))
				.andExpect(jsonPath("$.pedidosAbiertos[0].porLlegar").value(2));
	}

	@Test
	void revisarElPaqueteRegistraLaCompraYLoQueFaltaSigue() throws Exception {
		JsonNode p = crearPedido(paola, pedido(xela, deProducto(cuaderno, 50), nuevo("Goma nueva", 10)));
		String id = p.get("id").asString();
		String lineaCuaderno = p.get("lineas").get(0).get("id").asString();
		String lineaGoma = p.get("lineas").get(1).get("id").asString();

		recibir(id, revision(llego(lineaCuaderno, null, 20, false)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.compra.total").value(150.0))
				.andExpect(jsonPath("$.estado").value("parcial"));
		assertThat(stock(cuaderno)).isEqualTo(30);

		recibir(id, revision(llego(lineaGoma, null, 10, false)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Crea el producto \"Goma nueva\" antes de recibirlo"));
		UUID goma = crearOk(paola, simple("LIB-0002", "Goma blanca", 0));
		recibir(id, revision(llego(lineaGoma, goma, 10, false))).andExpect(status().isOk());
		assertThat(stock(goma)).isEqualTo(10);

		mvc.perform(con(paola, get("/api/v1/pedidos/" + id)))
				.andExpect(jsonPath("$.recepciones.length()").value(2))
				.andExpect(jsonPath("$.recepciones[0].factura").value("ENV-9"))
				.andExpect(jsonPath("$.lineas[0].recibidas").value(20))
				.andExpect(jsonPath("$.lineas[0].faltan").value(30))
				.andExpect(jsonPath("$.lineas[1].estado").value("completa"))
				.andExpect(jsonPath("$.lineas[1].nombre").value("Goma blanca"));

		// Ya no se espera lo demás.
		mvc.perform(con(paola, post("/api/v1/pedidos/" + id + "/cerrar")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.estado").value("recibido"));
		recibir(id, revision(llego(lineaCuaderno, null, 1, false)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Este pedido ya está cerrado"));
	}

	@Test
	void noEsperarElRestoCompletaLaLineaYCancelarLaQuita() throws Exception {
		JsonNode p = crearPedido(paola, pedido(xela, deProducto(cuaderno, 50), nuevo("Goma nueva", 10)));
		String id = p.get("id").asString();
		String lineaCuaderno = p.get("lineas").get(0).get("id").asString();
		String lineaGoma = p.get("lineas").get(1).get("id").asString();
		recibir(id, "{\"fecha\":\"" + hoy() + "\",\"lineas\":[" + llego(lineaCuaderno, null, 40, true)
				+ "],\"cancelar\":[\"" + lineaGoma + "\"]}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.estado").value("recibido"));
		recibir(id, revision(llego(lineaCuaderno, null, 1, false))).andExpect(status().isConflict());
	}

	@Test
	void soloSeEditaMientrasNoHaLlegadoNada() throws Exception {
		JsonNode p = crearPedido(paola, pedido(xela, deProducto(cuaderno, 50)));
		String id = p.get("id").asString();
		UUID otro = crearProveedor(paola, "{\"nombre\":\"Distribuidora El Sol\",\"surte\":[\"libreria\"]}");
		mvc.perform(conJson(paola, patch("/api/v1/pedidos/" + id), pedido(otro, deProducto(cuaderno, 5))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("El proveedor de un pedido no se cambia"));
		mvc.perform(conJson(paola, patch("/api/v1/pedidos/" + id), pedido(xela, deProducto(cuaderno, 60), nuevo("Clips", 3))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.lineas.length()").value(2))
				.andExpect(jsonPath("$.lineas[0].cantidad").value(60));
		mvc.perform(conJson(paola, patch("/api/v1/pedidos/" + id),
				pedido(xela, deProducto(cuaderno, 1), deProducto(cuaderno, 2))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Cuaderno está repetido en la lista: suma las cantidades"));

		String linea = leer(mvc.perform(con(paola, get("/api/v1/pedidos/" + id)))).get("lineas").get(0).get("id").asString();
		recibir(id, revision(llego(linea, null, 10, false))).andExpect(status().isOk());
		mvc.perform(conJson(paola, patch("/api/v1/pedidos/" + id), pedido(xela, deProducto(cuaderno, 5))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Este pedido ya no se puede editar: ya se revisó un paquete"));
	}

	@Test
	void loQueFaltaSePasaAUnPedidoNuevo() throws Exception {
		JsonNode p1 = crearPedido(paola, pedido(xela, deProducto(cuaderno, 50)));
		String id1 = p1.get("id").asString();
		String linea = p1.get("lineas").get(0).get("id").asString();
		recibir(id1, revision(llego(linea, null, 20, false))).andExpect(status().isOk());

		mvc.perform(con(paola, get("/api/v1/pedidos/pendientes").param("proveedorId", xela.toString())))
				.andExpect(jsonPath("$[0].numero").value("P-0001"))
				.andExpect(jsonPath("$[0].linea.faltan").value(30));

		String traer = "{\"productoId\":\"" + cuaderno + "\",\"presentacion\":\"unidad\",\"cantidad\":30,"
				+ "\"traerDe\":{\"pedidoId\":\"" + id1 + "\",\"lineaId\":\"" + linea + "\"}}";
		JsonNode p2 = crearPedido(paola, pedido(xela, traer));
		assertThat(p2.get("numero").asString()).isEqualTo("P-0002");
		mvc.perform(con(paola, get("/api/v1/pedidos/" + id1)))
				.andExpect(jsonPath("$.lineas[0].estado").value("movida"))
				.andExpect(jsonPath("$.lineas[0].movidaA").value("P-0002"))
				.andExpect(jsonPath("$.estado").value("recibido"));
		mvc.perform(conJson(paola, post("/api/v1/pedidos"), pedido(xela, traer)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Lo pendiente de Cuaderno ya no está disponible"));
		mvc.perform(con(paola, get("/api/v1/pedidos/pendientes").param("proveedorId", xela.toString())))
				.andExpect(jsonPath("$[0].numero").value("P-0002"));
	}

	@Test
	void cadaUnoVeSusPedidosYElNumeroEsUnoSolo() throws Exception {
		String id = crearPedido(paola, pedido(xela, deProducto(cuaderno, 5))).get("id").asString();
		UUID usb = crearOk(oscar, simple("TEC-0001", "USB", 4).replace("libreria", "tecnologia"));
		assertThat(crearPedido(oscar, pedido(xela, deProducto(usb, 3))).get("numero").asString()).isEqualTo("P-0002");

		mvc.perform(con(oscar, get("/api/v1/pedidos/" + id))).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Ese pedido ya no existe"));
		mvc.perform(con(oscar, get("/api/v1/pedidos"))).andExpect(jsonPath("$.length()").value(1));
		mvc.perform(con(oscar, post("/api/v1/pedidos/" + id + "/cerrar"))).andExpect(status().isNotFound());
		// Oscar no pide productos de Paola.
		mvc.perform(conJson(oscar, post("/api/v1/pedidos"), pedido(xela, deProducto(cuaderno, 1))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Uno de los productos ya no existe"));
		mvc.perform(con(entrar("carlos"), get("/api/v1/pedidos"))).andExpect(status().isForbidden());
	}

	@Test
	void revisarDosVecesConLaMismaClaveCuentaUnaVez() throws Exception {
		JsonNode p = crearPedido(paola, pedido(xela, deProducto(cuaderno, 50)));
		String id = p.get("id").asString();
		String cuerpo = revision(llego(p.get("lineas").get(0).get("id").asString(), null, 5, false));
		for (int i = 0; i < 2; i++) {
			mvc.perform(conJson(paola, post("/api/v1/pedidos/" + id + "/recibir"), cuerpo)
					.header("Idempotency-Key", "revision-clave-1"))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.estado").value("parcial"));
		}
		assertThat(stock(cuaderno)).isEqualTo(15);
	}
}
