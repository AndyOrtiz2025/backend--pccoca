package gt.pccoca.backend.devoluciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import gt.pccoca.backend.productos.PruebaProductos;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

class DevolucionTest extends PruebaProductos {

	private String carlos;
	private UUID cuaderno;
	private UUID lapicero;

	@BeforeEach
	void datos() throws Exception {
		carlos = entrar("carlos");
		cuaderno = crearOk(paola, simple("LIB-0001", "Cuaderno", 10));
		lapicero = crearOk(paola, simple("LIB-0002", "Lapicero", 10));
	}

	// ─── Ayudas ───

	/** Vende y devuelve el id del comprobante. */
	private String vender(String lineas, String vale) throws Exception {
		String cuerpo = "{\"lineas\":[" + lineas + "]" + (vale == null ? "" : ",\"vale\":" + vale) + "}";
		return leer(mvc.perform(conJson(carlos, post("/api/v1/ventas"), cuerpo)).andExpect(status().isOk()))
				.get("comprobante").get("id").asString();
	}

	private static String venta(UUID p, int n) {
		return "{\"productoId\":\"" + p + "\",\"tipo\":\"venta\",\"presentacion\":\"unidad\",\"cantidad\":" + n + "}";
	}

	private static String devuelto(UUID p, int n, String estado) {
		return "{\"productoId\":\"" + p + "\",\"presentacion\":\"unidad\",\"cantidad\":" + n + ",\"estado\":\"" + estado
				+ "\",\"nota\":\"No enciende\"}";
	}

	private static String llevo(UUID p, int n) {
		return "{\"productoId\":\"" + p + "\",\"presentacion\":\"unidad\",\"cantidad\":" + n + "}";
	}

	private static String conBoleta(String comprobante, String devuelto, String llevo, String autorizo) {
		return "{\"comprobanteId\":\"" + comprobante + "\",\"devuelto\":[" + devuelto + "],\"llevo\":[" + llevo + "]"
				+ (autorizo == null ? "" : ",\"autorizo\":" + autorizo) + "}";
	}

	private static String sinBoleta(String fecha, String devuelto, String llevo, String autorizo) {
		return "{\"fechaCompra\":\"" + fecha + "\",\"devuelto\":[" + devuelto + "],\"llevo\":[" + llevo + "]"
				+ (autorizo == null ? "" : ",\"autorizo\":" + autorizo) + "}";
	}

	private static final String PAOLA = "{\"por\":\"Paola\",\"motivo\":\"Cliente frecuente\"}";

	private ResultActions devolver(String cuerpo) throws Exception {
		return mvc.perform(conJson(carlos, post("/api/v1/devoluciones"), cuerpo));
	}

	private static String haceDias(int dias) {
		return LocalDate.now(ZoneId.of("America/Guatemala")).minusDays(dias).toString();
	}

	private int stock(UUID p) {
		return jdbc.queryForObject("SELECT stock_disponible FROM producto WHERE id = ?", Integer.class, p);
	}

	// ─── Con comprobante ───

	@Test
	void buscarLaVentaPorSuNumero() throws Exception {
		String boleta = vender(venta(cuaderno, 3), null);
		for (String numero : new String[] { "1", "000001", "No. 000001" }) {
			mvc.perform(con(carlos, get("/api/v1/devoluciones/venta").param("numero", numero)))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.id").value(boleta))
					.andExpect(jsonPath("$.numero").value("000001"))
					.andExpect(jsonPath("$.dias").value(0))
					.andExpect(jsonPath("$.anteriores").isEmpty())
					.andExpect(jsonPath("$.lineas[0].vendidas").value(3))
					.andExpect(jsonPath("$.lineas[0].disponibles").value(3))
					.andExpect(jsonPath("$.lineas[0].precioUnitario").value(12.0));
		}
		mvc.perform(con(carlos, get("/api/v1/devoluciones/venta").param("numero", "999")))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("No hay ninguna venta con ese número. Revisa el comprobante."));
		mvc.perform(con(carlos, get("/api/v1/devoluciones/venta").param("numero", "abc"))).andExpect(status().isNotFound());
	}

	@Test
	void buenEstadoVuelveAlStockYSeLlevaOtraCosa() throws Exception {
		String boleta = vender(venta(cuaderno, 3), null);
		devolver(conBoleta(boleta, devuelto(cuaderno, 1, "buen_estado"), llevo(lapicero, 2), null))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.devolucion.numero").value("D-000001"))
				.andExpect(jsonPath("$.devolucion.numeroCompra").value("000001"))
				.andExpect(jsonPath("$.devolucion.vez").value(1))
				.andExpect(jsonPath("$.devolucion.atendio").value("Carlos"))
				.andExpect(jsonPath("$.devolucion.saldo").value(12.0))
				.andExpect(jsonPath("$.devolucion.totalLlevo").value(24.0))
				.andExpect(jsonPath("$.devolucion.diferencia").value(12.0))
				.andExpect(jsonPath("$.devolucion.devuelto[0].estado").value("buen_estado"))
				.andExpect(jsonPath("$.devolucion.llevo[0].nombre").value("Lapicero"))
				.andExpect(jsonPath("$.devolucion.llevo[0].costoUnitario").doesNotExist())
				.andExpect(jsonPath("$.devolucion.autorizo").doesNotExist())
				.andExpect(jsonPath("$.productos.length()").value(2));
		assertThat(stock(cuaderno)).isEqualTo(8);
		assertThat(stock(lapicero)).isEqualTo(8);
		assertThat(jdbc.queryForList("SELECT detalle FROM movimiento_inventario WHERE tipo IN ('devolucion', 'cambio')",
				String.class)).containsExactly("Devolución D-000001", "Devolución D-000001");
		assertThat(jdbc.queryForObject("SELECT costo_unitario FROM linea_devolucion WHERE lado = 'llevo'", Double.class))
				.isEqualTo(7.5);
	}

	@Test
	void elSaldoSeUsaCompleto() throws Exception {
		String boleta = vender(venta(cuaderno, 2), null);
		devolver(conBoleta(boleta, devuelto(cuaderno, 2, "buen_estado"), llevo(lapicero, 1), null))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Falta escoger Q 12.00: el saldo a favor se usa completo, no se devuelve dinero"));
		devolver(conBoleta(boleta, devuelto(cuaderno, 2, "buen_estado"), "", null))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Agrega lo que se lleva: el saldo no se devuelve en dinero"));
		assertThat(stock(cuaderno)).isEqualTo(8);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM devolucion", Integer.class)).isZero();
	}

	@Test
	void nuncaMasDeLoVendidoYLaBoletaUsadaPideAutorizacion() throws Exception {
		String boleta = vender(venta(cuaderno, 3), null);
		devolver(conBoleta(boleta, devuelto(cuaderno, 4, "buen_estado"), llevo(lapicero, 4), null))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("De Cuaderno solo se pueden devolver 3"));
		devolver(conBoleta(boleta, devuelto(lapicero, 1, "buen_estado"), llevo(lapicero, 1), null))
				.andExpect(jsonPath("$.message").value("Lapicero no está en esa venta"));
		devolver(conBoleta(boleta, devuelto(cuaderno, 1, "buen_estado"), llevo(cuaderno, 1), null))
				.andExpect(status().isCreated());

		devolver(conBoleta(boleta, devuelto(cuaderno, 2, "buen_estado"), llevo(cuaderno, 2), null))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message")
						.value("Esta boleta ya se usó en la devolución D-000001: necesita la autorización de Paola u Oscar"));
		devolver(conBoleta(boleta, devuelto(cuaderno, 2, "buen_estado"), llevo(cuaderno, 2), PAOLA))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.devolucion.vez").value(2))
				.andExpect(jsonPath("$.devolucion.autorizo.por").value("Paola"));
		devolver(conBoleta(boleta, devuelto(cuaderno, 1, "buen_estado"), llevo(cuaderno, 1), PAOLA))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Cuaderno ya se devolvió completo"));

		mvc.perform(con(carlos, get("/api/v1/devoluciones/venta").param("numero", "1")))
				.andExpect(jsonPath("$.anteriores.length()").value(2))
				.andExpect(jsonPath("$.anteriores[0].numero").value("D-000001"))
				.andExpect(jsonPath("$.anteriores[0].devuelto[0].nombre").value("Cuaderno"))
				.andExpect(jsonPath("$.lineas[0].devueltas").value(3))
				.andExpect(jsonPath("$.lineas[0].disponibles").value(0));
	}

	@Test
	void conValeSeReconoceLoQuePagoDeVerdad() throws Exception {
		// 3 cuadernos: Q 36 − vale Q 5 = Q 31 cobrados.
		String boleta = vender(venta(cuaderno, 3), "{\"monto\":5,\"autorizo\":\"Oscar\",\"motivo\":\"Cliente frecuente\"}");
		mvc.perform(con(carlos, get("/api/v1/devoluciones/venta").param("numero", "1")))
				.andExpect(jsonPath("$.lineas[0].precioUnitario").value(10.33));
		devolver(conBoleta(boleta, devuelto(cuaderno, 1, "buen_estado"), llevo(lapicero, 1), null))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.devolucion.saldo").value(10.33));
		// Entre las dos devoluciones suman exacto lo cobrado: 10.33 + 20.67 = 31.
		devolver(conBoleta(boleta, devuelto(cuaderno, 2, "buen_estado"), llevo(lapicero, 2), PAOLA))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.devolucion.saldo").value(20.67))
				.andExpect(jsonPath("$.devolucion.diferencia").value(3.33));
	}

	@Test
	void defectuosoNoVuelveYSeLeReclamaAlProveedor() throws Exception {
		UUID xela = UUID.fromString(leer(mvc.perform(conJson(paola, post("/api/v1/proveedores"),
				"{\"nombre\":\"Importadora Xela\",\"surte\":[\"libreria\"]}"))).get("id").asString());
		jdbc.update("UPDATE producto SET proveedor_id = ? WHERE id = ?", xela, cuaderno);
		String boleta = vender(venta(cuaderno, 2) + "," + venta(lapicero, 1), null);

		devolver(conBoleta(boleta, devuelto(cuaderno, 1, "defectuoso") + "," + devuelto(lapicero, 1, "defectuoso"),
				llevo(cuaderno, 2), null))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.devolucion.devuelto[0].nota").value("No enciende"));
		// No volvieron: 10 − 2 vendidos − 2 llevados.
		assertThat(stock(cuaderno)).isEqualTo(6);
		assertThat(stock(lapicero)).isEqualTo(9);
		// El lapicero no tiene proveedor: no hay a quién reclamarle (cuenta como pérdida).
		assertThat(jdbc.queryForList("SELECT motivo FROM reclamo WHERE devolucion_id IS NOT NULL AND admin = 'paola'"
				+ " AND estado = 'pendiente' AND costo_unitario = 7.50", String.class)).containsExactly("No enciende");
		mvc.perform(con(paola, get("/api/v1/proveedores/" + xela)))
				.andExpect(jsonPath("$.reclamos[0].devolucionId").exists());
	}

	// ─── Plazo y sin comprobante ───

	@Test
	void despuesDeTresDiasPideAutorizacion() throws Exception {
		String boleta = vender(venta(cuaderno, 1), null);
		jdbc.update("UPDATE comprobante SET fecha = fecha - interval '5 days'");
		devolver(conBoleta(boleta, devuelto(cuaderno, 1, "buen_estado"), llevo(lapicero, 1), null))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Pasaron 5 días desde la compra: necesita la autorización de Paola u Oscar"));
		devolver(conBoleta(boleta, devuelto(cuaderno, 1, "buen_estado"), llevo(lapicero, 1), PAOLA))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.devolucion.dias").value(5))
				.andExpect(jsonPath("$.devolucion.autorizo.motivo").value("Cliente frecuente"));
	}

	@Test
	void sinComprobanteValeElPrecioDeHoy() throws Exception {
		devolver(sinBoleta(haceDias(1), devuelto(cuaderno, 1, "buen_estado"), llevo(lapicero, 1), null))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.devolucion.comprobanteId").doesNotExist())
				.andExpect(jsonPath("$.devolucion.vez").doesNotExist())
				.andExpect(jsonPath("$.devolucion.fechaCompra").value(haceDias(1)))
				.andExpect(jsonPath("$.devolucion.saldo").value(12.0));
		devolver(sinBoleta(haceDias(-1), devuelto(cuaderno, 1, "buen_estado"), llevo(lapicero, 1), null))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("La fecha de compra no puede ser futura"));
		devolver(sinBoleta(haceDias(4), devuelto(cuaderno, 1, "buen_estado"), llevo(lapicero, 1), null))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Pasaron 4 días desde la compra: necesita la autorización de Paola u Oscar"));
		devolver(sinBoleta(haceDias(0), "{\"productoId\":\"" + cuaderno
				+ "\",\"presentacion\":\"paquete\",\"cantidad\":1,\"estado\":\"buen_estado\"}", llevo(lapicero, 1), null))
				.andExpect(jsonPath("$.message").value("Cuaderno no se vende por caja"));
		devolver("{\"devuelto\":[" + devuelto(cuaderno, 1, "buen_estado") + "],\"llevo\":[" + llevo(lapicero, 1) + "]}")
				.andExpect(jsonPath("$.message").value("Escribe cuándo lo compró"));
	}

	// ─── Lo que se lleva ───

	@Test
	void loQueSeLlevaSeRevisaComoUnaVenta() throws Exception {
		devolver(sinBoleta(haceDias(0), devuelto(cuaderno, 1, "buen_estado"), llevo(lapicero, 11), null))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Lapicero: No hay suficiente stock"));
		devolver(sinBoleta(haceDias(0), devuelto(cuaderno, 1, "buen_estado"), llevo(lapicero, 1) + "," + llevo(lapicero, 1),
				null))
				.andExpect(jsonPath("$.message").value("Un producto que se lleva está repetido: suma las cantidades"));
		mvc.perform(conJson(paola, post("/api/v1/productos/" + lapicero + "/activo"), "{\"activo\":false}"));
		devolver(sinBoleta(haceDias(0), devuelto(cuaderno, 1, "buen_estado"), llevo(lapicero, 1), null))
				.andExpect(jsonPath("$.message").value("Uno de los productos que se lleva ya no existe"));
		assertThat(stock(cuaderno)).isEqualTo(10);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM devolucion", Integer.class)).isZero();
	}

	@Test
	void conLaMismaClaveSeRegistraUnaSolaVez() throws Exception {
		String cuerpo = sinBoleta(haceDias(0), devuelto(cuaderno, 1, "buen_estado"), llevo(lapicero, 1), null);
		for (int i = 0; i < 2; i++) {
			mvc.perform(conJson(carlos, post("/api/v1/devoluciones"), cuerpo).header("Idempotency-Key", "devolucion-1"))
					.andExpect(status().isCreated())
					.andExpect(jsonPath("$.devolucion.numero").value("D-000001"));
		}
		assertThat(stock(lapicero)).isEqualTo(9);
	}

	// ─── Quién ve qué ───

	@Test
	void elEmpleadoDevuelveYCadaAdminVeLasDeSusCategorias() throws Exception {
		devolver(sinBoleta(haceDias(0), devuelto(cuaderno, 1, "buen_estado"), llevo(lapicero, 1), null))
				.andExpect(status().isCreated());
		mvc.perform(con(carlos, get("/api/v1/devoluciones"))).andExpect(jsonPath("$.length()").value(1));
		mvc.perform(con(paola, get("/api/v1/devoluciones"))).andExpect(jsonPath("$[0].numero").value("D-000001"));
		mvc.perform(con(oscar, get("/api/v1/devoluciones"))).andExpect(jsonPath("$").isEmpty());
		mvc.perform(conJson(paola, post("/api/v1/devoluciones"),
				sinBoleta(haceDias(0), devuelto(cuaderno, 1, "buen_estado"), llevo(lapicero, 1), null)))
				.andExpect(status().isForbidden());
		mvc.perform(con(paola, get("/api/v1/devoluciones/venta").param("numero", "1"))).andExpect(status().isForbidden());
	}
}
