package gt.pccoca.backend.ventas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import gt.pccoca.backend.productos.PruebaProductos;
import gt.pccoca.backend.ventas.service.ReglasVenta;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

class VentaControllerTest extends PruebaProductos {

	private String carlos;

	@BeforeEach
	void entrarEmpleado() throws Exception {
		carlos = entrar("carlos");
	}

	private static String linea(UUID id, String tipo, String presentacion, int cantidad, String motivo) {
		return """
				{"productoId":"%s","tipo":"%s","presentacion":"%s","cantidad":%d%s}
				""".formatted(id, tipo, presentacion, cantidad, motivo == null ? "" : ",\"motivo\":\"" + motivo + "\"");
	}

	private static String venta(UUID id, int cantidad) {
		return linea(id, "venta", "unidad", cantidad, null);
	}

	private static String carrito(String... lineas) {
		return "{\"lineas\":[" + String.join(",", lineas) + "]}";
	}

	private static String conVale(String monto, String... lineas) {
		return "{\"lineas\":[" + String.join(",", lineas)
				+ "],\"vale\":{\"monto\":" + monto + ",\"autorizo\":\"Paola\",\"motivo\":\"Cliente frecuente\"}}";
	}

	private ResultActions vender(String token, String cuerpo) throws Exception {
		return mvc.perform(conJson(token, post("/api/v1/ventas"), cuerpo));
	}

	private ResultActions vender(String token, String cuerpo, String clave) throws Exception {
		return mvc.perform(conJson(token, post("/api/v1/ventas"), cuerpo).header("Idempotency-Key", clave));
	}

	private int stock(UUID id) {
		return jdbc.queryForObject("SELECT stock_disponible FROM producto WHERE id = ?", Integer.class, id);
	}

	private int comprobantes() {
		return jdbc.queryForObject("SELECT count(*) FROM comprobante", Integer.class);
	}

	// ─── Venta normal ───

	@Test
	void ventaMixtaConComprobanteYMermaDescuentaTodo() throws Exception {
		UUID cuaderno = crearOk(paola, simple("LIB-0001", "Cuaderno", 10));
		UUID lapiz = crearOk(paola, enCaja("LIB-0002", "Lápiz", 3, 5));

		vender(carlos, carrito(venta(cuaderno, 3), linea(lapiz, "venta", "paquete", 1, null),
				linea(cuaderno, "merma", "unidad", 1, "Mojado")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.comprobante.numero").value("000001"))
				.andExpect(jsonPath("$.comprobante.atendio").value("Carlos"))
				.andExpect(jsonPath("$.comprobante.usuario").value("carlos"))
				.andExpect(jsonPath("$.comprobante.total").value(58.0))
				.andExpect(jsonPath("$.comprobante.subtotal").doesNotExist())
				.andExpect(jsonPath("$.comprobante.lineas.length()").value(2))
				.andExpect(jsonPath("$.comprobante.lineas[0].precioUnitario").value(12.0))
				.andExpect(jsonPath("$.comprobante.lineas[0].subtotal").value(36.0))
				.andExpect(jsonPath("$.comprobante.lineas[1].presentacion").value("paquete"))
				.andExpect(jsonPath("$.comprobante.lineas[1].nombrePaquete").value("Caja"))
				.andExpect(jsonPath("$.comprobante.lineas[0].costoUnitario").doesNotExist())
				.andExpect(jsonPath("$.consumos").value(0))
				.andExpect(jsonPath("$.mermas").value(1))
				.andExpect(jsonPath("$.productos.length()").value(2))
				.andExpect(jsonPath("$.productos[0].costo").doesNotExist());

		assertThat(stock(cuaderno)).isEqualTo(6);
		assertThat(jdbc.queryForObject("SELECT stock_paquetes FROM producto WHERE id = ?", Integer.class, lapiz))
				.isEqualTo(2);
		assertThat(jdbc.queryForList("SELECT detalle FROM movimiento_inventario", String.class)).contains("Comprobante 000001", "Mojado");
		// El costo real de lo que salió queda en la línea (para la ganancia del reporte).
		assertThat(jdbc.queryForList("SELECT costo_unitario FROM linea_comprobante ORDER BY orden", Double.class))
				.containsExactly(7.5, 18.0);
	}

	@Test
	void elMayoreoLoCalculaElServidor() throws Exception {
		UUID hojas = crearOk(paola, """
				{"nombre":"Hoja bond","codigo":"LIB-0003","categoria":"libreria","precio":1,"costo":0.5,
				 "mayoreo":{"desde":10,"precio":0.8},"aplicaConsumoInterno":false,"stockInicial":100,
				 "alerta":{"bajo":7,"medio":20}}
				""");
		vender(carlos, carrito(venta(hojas, 9), venta(hojas, 10)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.comprobante.lineas[0].precioUnitario").value(1.0))
				.andExpect(jsonPath("$.comprobante.lineas[1].precioUnitario").value(0.8))
				.andExpect(jsonPath("$.comprobante.total").value(17.0));
	}

	@Test
	void soloConsumoInternoNoGastaNumero() throws Exception {
		UUID papel = crearOk(paola, """
				{"nombre":"Papel de impresora","codigo":"LIB-0004","categoria":"libreria","precio":45,"costo":38,
				 "aplicaConsumoInterno":true,"stockInicial":5,"alerta":{"bajo":1,"medio":2}}
				""");
		vender(carlos, carrito(linea(papel, "consumo_interno", "unidad", 1, null)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.comprobante").isEmpty())
				.andExpect(jsonPath("$.consumos").value(1));
		vender(carlos, carrito(venta(papel, 1)))
				.andExpect(jsonPath("$.comprobante.numero").value("000001"));
		assertThat(stock(papel)).isEqualTo(3);
	}

	@Test
	void seCobraConElPrecioDeAhoraYElCostoSaleDeLosLotes() throws Exception {
		UUID cuaderno = crearOk(paola, simple("LIB-0010", "Cuaderno", 10));
		jdbc.update("INSERT INTO lote (producto_id, orden, unidades, costo) VALUES (?, 0, 4, 6.00)", cuaderno);
		mvc.perform(conJson(paola, post("/api/v1/productos/" + cuaderno + "/precio"),
				"{\"presentacion\":\"unidad\",\"precio\":14,\"cuando\":\"al_acabarse\"}"))
				.andExpect(status().isOk());

		// Salen 5: 4 del lote viejo (Q 6) y 1 al costo actual (Q 7.50) → Q 6.30 por unidad.
		vender(carlos, carrito(venta(cuaderno, 5)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.comprobante.lineas[0].precioUnitario").value(12.0))
				// Se acabaron las anteriores: el siguiente cliente ya paga el precio nuevo.
				.andExpect(jsonPath("$.productos[0].precio").value(14.0));
		assertThat(jdbc.queryForObject("SELECT costo_unitario FROM linea_comprobante", Double.class)).isEqualTo(6.3);
	}

	// ─── Reglas ───

	@Test
	void cadaLineaSeRevisaConLosMensajesDelFront() throws Exception {
		UUID cuaderno = crearOk(paola, simple("LIB-0001", "Cuaderno", 10));
		vender(carlos, "{\"lineas\":[]}").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("El carrito está vacío"));
		vender(carlos, carrito(linea(cuaderno, "consumo_interno", "unidad", 1, null)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Cuaderno: Este producto no aplica a consumo interno"));
		vender(carlos, carrito(linea(cuaderno, "merma", "unidad", 1, "  ")))
				.andExpect(jsonPath("$.message").value("Cuaderno: El motivo de la merma es obligatorio"));
		vender(carlos, carrito(linea(cuaderno, "venta", "paquete", 1, null)))
				.andExpect(jsonPath("$.message").value("Cuaderno: Este producto no se vende por paquete"));
		vender(carlos, carrito(venta(cuaderno, 0)))
				.andExpect(jsonPath("$.message").value("La cantidad debe ser mayor a 0"));
		vender(carlos, carrito(venta(cuaderno, 10_001)))
				.andExpect(jsonPath("$.message").value("Revisa la cantidad: máximo 10,000"));
		vender(carlos, carrito(venta(UUID.randomUUID(), 1))).andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Un producto del carrito ya no existe"));
		assertThat(stock(cuaderno)).isEqualTo(10);
	}

	@Test
	void siUnaLineaNoAlcanzaNoSeDescuentaNada() throws Exception {
		UUID cuaderno = crearOk(paola, simple("LIB-0001", "Cuaderno", 10));
		UUID lapicero = crearOk(paola, simple("LIB-0002", "Lapicero", 2));
		vender(carlos, carrito(venta(cuaderno, 4), venta(lapicero, 3)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("STOCK_INSUFICIENTE"))
				.andExpect(jsonPath("$.message").value("Lapicero: No hay suficiente stock"));
		assertThat(stock(cuaderno)).isEqualTo(10);
		assertThat(comprobantes()).isZero();
		// El número no se gastó.
		vender(carlos, carrito(venta(cuaderno, 1))).andExpect(jsonPath("$.comprobante.numero").value("000001"));
	}

	@Test
	void unProductoDesactivadoYaNoSeVende() throws Exception {
		UUID cuaderno = crearOk(paola, simple("LIB-0001", "Cuaderno", 10));
		mvc.perform(conJson(paola, post("/api/v1/productos/" + cuaderno + "/activo"), "{\"activo\":false}"))
				.andExpect(status().is2xxSuccessful());
		vender(carlos, carrito(venta(cuaderno, 1))).andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Un producto del carrito ya no existe"));
	}

	@Test
	void soloElEmpleadoVende() throws Exception {
		UUID cuaderno = crearOk(paola, simple("LIB-0001", "Cuaderno", 10));
		vender(paola, carrito(venta(cuaderno, 1))).andExpect(status().isForbidden());
		vender(oscar, carrito(venta(cuaderno, 1))).andExpect(status().isForbidden());
		mvc.perform(conJson(paola, post("/api/v1/ventas/vale"), "{\"lineas\":[" + venta(cuaderno, 1) + "],\"monto\":1}"))
				.andExpect(status().isForbidden());
		assertThat(stock(cuaderno)).isEqualTo(10);
	}

	// ─── Vale de descuento ───

	@Test
	void revisarValeSoloDiceSiSePuedeYElTotal() throws Exception {
		UUID cuaderno = crearOk(paola, simple("LIB-0001", "Cuaderno", 10));
		// 3 cuadernos: Q 36.00, costaron Q 22.50.
		String lineas = "{\"lineas\":[" + venta(cuaderno, 3) + "],\"monto\":";
		mvc.perform(conJson(carlos, post("/api/v1/ventas/vale"), lineas + "13.5}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.subtotal").value(36.0))
				.andExpect(jsonPath("$.descuento").value(13.5))
				.andExpect(jsonPath("$.total").value(22.5))
				.andExpect(jsonPath("$.costo").doesNotExist());
		mvc.perform(conJson(carlos, post("/api/v1/ventas/vale"), lineas + "13.51}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value(ReglasVenta.DESCUENTO_NO_FACTIBLE));
		mvc.perform(conJson(carlos, post("/api/v1/ventas/vale"), lineas + "1.005}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("El monto solo puede tener centavos (2 decimales)"));
	}

	@Test
	void elValeSeRepartePorLineaYElSobranteVaALaMasGrande() throws Exception {
		UUID cuaderno = crearOk(paola, simple("LIB-0001", "Cuaderno", 10));
		UUID lapiz = crearOk(paola, enCaja("LIB-0002", "Lápiz", 3, 5));
		// Q 36 + Q 22 = Q 58; vale de Q 10 → 6.20 y 3.79, el centavo que sobra a la de Q 36.
		vender(carlos, conVale("10", venta(cuaderno, 3), linea(lapiz, "venta", "paquete", 1, null)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.comprobante.subtotal").value(58.0))
				.andExpect(jsonPath("$.comprobante.total").value(48.0))
				.andExpect(jsonPath("$.comprobante.vale.autorizo").value("Paola"))
				.andExpect(jsonPath("$.comprobante.vale.motivo").value("Cliente frecuente"))
				.andExpect(jsonPath("$.comprobante.lineas[0].descuento").value(6.21))
				.andExpect(jsonPath("$.comprobante.lineas[1].descuento").value(3.79));
	}

	@Test
	void unValeQueDejaPerdidaNoRegistraLaVenta() throws Exception {
		UUID cuaderno = crearOk(paola, simple("LIB-0001", "Cuaderno", 10));
		vender(carlos, conVale("14", venta(cuaderno, 3)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value(ReglasVenta.DESCUENTO_NO_FACTIBLE));
		vender(carlos, "{\"lineas\":[" + venta(cuaderno, 3) + "],\"vale\":{\"monto\":5,\"autorizo\":\"Ana\",\"motivo\":\"Cliente\"}}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Elige quién autorizó el descuento"));
		assertThat(stock(cuaderno)).isEqualTo(10);
		assertThat(comprobantes()).isZero();
	}

	// ─── Doble clic y ventas al mismo tiempo ───

	@Test
	void conLaMismaClaveSeRegistraUnaSolaVez() throws Exception {
		UUID cuaderno = crearOk(paola, simple("LIB-0001", "Cuaderno", 10));
		String cuerpo = carrito(venta(cuaderno, 2));
		vender(carlos, cuerpo, "venta-clave-123").andExpect(jsonPath("$.comprobante.numero").value("000001"));
		vender(carlos, cuerpo, "venta-clave-123").andExpect(status().isOk())
				.andExpect(jsonPath("$.comprobante.numero").value("000001"))
				.andExpect(jsonPath("$.productos[0].nombre").value("Cuaderno"));
		assertThat(stock(cuaderno)).isEqualTo(8);
		assertThat(comprobantes()).isEqualTo(1);
		vender(carlos, carrito(venta(cuaderno, 3)), "venta-clave-123").andExpect(status().isConflict());
	}

	@Test
	void dosVendenLaUltimaUnidadAlMismoTiempoYSoloUnoPuede() throws Exception {
		UUID cuaderno = crearOk(paola, simple("LIB-0001", "Cuaderno", 1));
		String ana = entrar("ana");
		List<Integer> codigos = alMismoTiempo(List.of(carlos, ana), List.of(carrito(venta(cuaderno, 1)),
				carrito(venta(cuaderno, 1))));
		assertThat(codigos).containsExactlyInAnyOrder(200, 409);
		assertThat(stock(cuaderno)).isZero();
		assertThat(comprobantes()).isEqualTo(1);
	}

	@Test
	void ventasEnDistintoOrdenNoSeTrabanNiDejanHuecos() throws Exception {
		UUID a = crearOk(paola, simple("LIB-0001", "Cuaderno", 10));
		UUID b = crearOk(paola, simple("LIB-0002", "Lapicero", 10));
		String ana = entrar("ana");
		List<String> tokens = new ArrayList<>();
		List<String> cuerpos = new ArrayList<>();
		for (int i = 0; i < 10; i++) {
			tokens.add(i % 2 == 0 ? carlos : ana);
			cuerpos.add(i % 2 == 0 ? carrito(venta(a, 1), venta(b, 1)) : carrito(venta(b, 1), venta(a, 1)));
		}
		assertThat(alMismoTiempo(tokens, cuerpos)).containsOnly(200);
		assertThat(stock(a)).isZero();
		assertThat(stock(b)).isZero();
		assertThat(jdbc.queryForList("SELECT numero FROM comprobante ORDER BY numero", String.class))
				.containsExactly("000001", "000002", "000003", "000004", "000005", "000006", "000007", "000008",
						"000009", "000010");
	}

	private List<Integer> alMismoTiempo(List<String> tokens, List<String> cuerpos) throws Exception {
		CountDownLatch salida = new CountDownLatch(1);
		List<Future<Integer>> resultados = new ArrayList<>();
		try (ExecutorService hilos = Executors.newFixedThreadPool(tokens.size())) {
			for (int i = 0; i < tokens.size(); i++) {
				String token = tokens.get(i);
				String cuerpo = cuerpos.get(i);
				resultados.add(hilos.submit(() -> {
					salida.await();
					return vender(token, cuerpo).andReturn().getResponse().getStatus();
				}));
			}
			salida.countDown();
		}
		List<Integer> codigos = new ArrayList<>();
		for (Future<Integer> r : resultados) {
			codigos.add(r.get());
		}
		return codigos;
	}
}
