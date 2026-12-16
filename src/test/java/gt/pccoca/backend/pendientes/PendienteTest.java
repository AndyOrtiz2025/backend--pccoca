package gt.pccoca.backend.pendientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import gt.pccoca.backend.productos.PruebaProductos;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

class PendienteTest extends PruebaProductos {

	private String carlos;
	private UUID cuaderno;

	@BeforeEach
	void datos() throws Exception {
		carlos = entrar("carlos");
		cuaderno = crearOk(paola, simple("LIB-0001", "Cuaderno", 10));
	}

	// ─── Ayudas ───

	private String crearCuenta(String nombre, String grupo) throws Exception {
		return leer(mvc.perform(conJson(carlos, post("/api/v1/cuentas"),
				"{\"nombre\":\"" + nombre + "\",\"grupo\":\"" + grupo + "\",\"telefono\":\"5412-8890\"}"))
				.andExpect(status().isCreated())).get("id").asString();
	}

	private ResultActions cargo(String cuenta, String cuerpo) throws Exception {
		return mvc.perform(conJson(carlos, post("/api/v1/cuentas/" + cuenta + "/cargos"), cuerpo));
	}

	private String cargoProducto(String cuenta, int cantidad) throws Exception {
		return leer(cargo(cuenta, "{\"tipo\":\"producto\",\"productoId\":\"" + cuaderno + "\",\"cantidad\":" + cantidad
				+ ",\"llevadoPor\":\"Ana Ruiz\"}").andExpect(status().isCreated())).get("id").asString();
	}

	private ResultActions abonar(String cuenta, String monto) throws Exception {
		return mvc.perform(conJson(carlos, post("/api/v1/cuentas/" + cuenta + "/abonos"), "{\"monto\":" + monto + "}"));
	}

	private ResultActions pagar(String cuenta, String... cargos) throws Exception {
		return mvc.perform(conJson(carlos, post("/api/v1/cuentas/" + cuenta + "/pagar-cargos"),
				"{\"cargoIds\":[\"" + String.join("\",\"", cargos) + "\"],\"nota\":\"Pagó la directora\"}"));
	}

	private int stock() {
		return jdbc.queryForObject("SELECT stock_disponible FROM producto WHERE id = ?", Integer.class, cuaderno);
	}

	// ─── Cuentas ───

	@Test
	void cuentasSinNombresRepetidos() throws Exception {
		String id = crearCuenta("Escuela La Paz", "organizacion");
		mvc.perform(conJson(carlos, post("/api/v1/cuentas"), "{\"nombre\":\"escuela  la páz\",\"grupo\":\"organizacion\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Ya existe \"escuela la páz\". Búscalo en la lista."));
		// En el otro grupo sí se puede.
		crearCuenta("Escuela La Paz", "individual");
		mvc.perform(conJson(carlos, post("/api/v1/cuentas"), "{\"nombre\":\"Juan\",\"grupo\":\"individual\",\"telefono\":\"123\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Teléfono de 8 dígitos (ej. 5412-8890)"));
		mvc.perform(conJson(carlos, patch("/api/v1/cuentas/" + id),
				"{\"nombre\":\"Escuela La Paz\",\"grupo\":\"organizacion\",\"notas\":\"Paga cada fin de mes\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.notas").value("Paga cada fin de mes"))
				.andExpect(jsonPath("$.telefono").doesNotExist());
		mvc.perform(con(carlos, get("/api/v1/cuentas/" + UUID.randomUUID()))).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Ese cliente ya no existe"));
	}

	@Test
	void soloSeEliminaConSaldoCeroYSeConservaElHistorial() throws Exception {
		String id = crearCuenta("Juan Pérez", "individual");
		cargoProducto(id, 2);
		mvc.perform(con(carlos, delete("/api/v1/cuentas/" + id))).andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Solo se puede eliminar un cliente con saldo Q 0.00"));
		abonar(id, "24").andExpect(status().isOk());
		mvc.perform(con(carlos, delete("/api/v1/cuentas/" + id))).andExpect(status().isNoContent());
		mvc.perform(con(carlos, get("/api/v1/cuentas"))).andExpect(jsonPath("$").isEmpty());
		mvc.perform(con(carlos, get("/api/v1/cuentas/" + id))).andExpect(status().isNotFound());
		assertThat(jdbc.queryForObject("SELECT count(*) FROM cargo", Integer.class)).isEqualTo(1);
		// Puede volver con el mismo nombre.
		crearCuenta("Juan Pérez", "individual");
	}

	// ─── Cargos ───

	@Test
	void unCargoDeProductoDescuentaStockConElPrecioDeHoy() throws Exception {
		String escuela = crearCuenta("Escuela La Paz", "organizacion");
		cargo(escuela, "{\"tipo\":\"producto\",\"productoId\":\"" + cuaderno + "\",\"cantidad\":3,\"llevadoPor\":\"Ana Ruiz\"}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.descripcion").value("Cuaderno"))
				.andExpect(jsonPath("$.precioUnitario").value(12.0))
				.andExpect(jsonPath("$.llevadoPor").value("Ana Ruiz"))
				.andExpect(jsonPath("$.registradoPor").value("Carlos"))
				.andExpect(jsonPath("$.costoUnitario").doesNotExist());
		assertThat(stock()).isEqualTo(7);
		assertThat(jdbc.queryForList("SELECT detalle FROM movimiento_inventario WHERE tipo = 'fiado'", String.class))
				.containsExactly("Fiado · Escuela La Paz");
		assertThat(jdbc.queryForObject("SELECT costo_unitario FROM cargo", Double.class)).isEqualTo(7.5);

		// Un individual no anota quién se lo llevó; lo libre no toca el stock.
		String juan = crearCuenta("Juan", "individual");
		cargo(juan, "{\"tipo\":\"libre\",\"descripcion\":\"Impresiones a color\",\"cantidad\":10,\"precioUnitario\":1.5,"
				+ "\"llevadoPor\":\"Otro\"}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.llevadoPor").doesNotExist())
				.andExpect(jsonPath("$.productoId").doesNotExist());
		assertThat(stock()).isEqualTo(7);

		cargo(juan, "{\"tipo\":\"producto\",\"productoId\":\"" + cuaderno + "\",\"cantidad\":8}")
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Cuaderno: No hay suficiente stock"));
		mvc.perform(conJson(paola, post("/api/v1/productos/" + cuaderno + "/activo"), "{\"activo\":false}"));
		cargo(juan, "{\"tipo\":\"producto\",\"productoId\":\"" + cuaderno + "\",\"cantidad\":1}")
				.andExpect(jsonPath("$.message").value("Ese producto ya no existe"));
		assertThat(stock()).isEqualTo(7);
	}

	@Test
	void corregirUnCargoRespetaElPrecioDelDiaQueSeLoLlevo() throws Exception {
		String cuenta = crearCuenta("Escuela La Paz", "organizacion");
		String id = cargoProducto(cuenta, 2);
		jdbc.update("UPDATE producto SET precio = 14 WHERE id = ?", cuaderno);
		String url = "/api/v1/cuentas/" + cuenta + "/cargos/" + id;

		mvc.perform(conJson(entrar("ana"), patch(url), "{\"tipo\":\"producto\",\"cantidad\":3,\"nota\":\"Eran 3\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.cantidad").value(3))
				.andExpect(jsonPath("$.precioUnitario").value(12.0))
				.andExpect(jsonPath("$.nota").value("Eran 3"))
				.andExpect(jsonPath("$.editado.por").value("Ana"));
		assertThat(stock()).isEqualTo(7);
		mvc.perform(conJson(carlos, patch(url), "{\"tipo\":\"producto\",\"cantidad\":1}")).andExpect(status().isOk());
		assertThat(stock()).isEqualTo(9);
		assertThat(jdbc.queryForList("SELECT detalle FROM movimiento_inventario WHERE tipo = 'fiado' ORDER BY fecha",
				String.class)).containsExactly("Fiado · Escuela La Paz", "Fiado · Escuela La Paz (corrección)",
						"Fiado · Escuela La Paz (corrección)");

		mvc.perform(conJson(carlos, patch(url), "{\"tipo\":\"libre\",\"cantidad\":1,\"descripcion\":\"Algo\",\"precioUnitario\":5}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("El tipo del cargo no coincide"));
	}

	@Test
	void loYaPagadoNoSePuedeCorregir() throws Exception {
		String cuenta = crearCuenta("Juan", "individual");
		String a = cargoProducto(cuenta, 2);
		String b = cargoProducto(cuenta, 3);
		abonar(cuenta, "30").andExpect(status().isOk());
		// Debe Q 60 − 30: bajar el de 3 a 1 dejaría el total (Q 36) por encima de lo pagado: sí se puede.
		mvc.perform(conJson(carlos, patch("/api/v1/cuentas/" + cuenta + "/cargos/" + b), "{\"tipo\":\"producto\",\"cantidad\":1}"))
				.andExpect(status().isOk());
		// Bajar el de 2 a 1 dejaría Q 24, menos de los Q 30 que ya pagó.
		mvc.perform(conJson(carlos, patch("/api/v1/cuentas/" + cuenta + "/cargos/" + a), "{\"tipo\":\"producto\",\"cantidad\":1}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Ya pagó Q 30.00: el total de la cuenta no puede quedar en menos de eso"));
		pagar(cuenta, a).andExpect(status().isOk());
		mvc.perform(conJson(carlos, patch("/api/v1/cuentas/" + cuenta + "/cargos/" + a), "{\"tipo\":\"producto\",\"cantidad\":3}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Ese cargo ya se pagó: ya no se puede editar"));
	}

	// ─── Pagos ───

	@Test
	void unAbonoNoPasaDeLoQueDebe() throws Exception {
		String cuenta = crearCuenta("Juan", "individual");
		abonar(cuenta, "5").andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Esta cuenta no tiene saldo pendiente"));
		cargoProducto(cuenta, 2);
		abonar(cuenta, "24.01").andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("El abono no puede ser mayor a lo que debe (Q 24.00)"));
		abonar(cuenta, "0").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("El monto debe ser mayor a Q 0.00"));
		abonar(cuenta, "10")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.pago.tipo").value("abono"))
				.andExpect(jsonPath("$.pago.saldoDespues").value(14.0))
				.andExpect(jsonPath("$.pago.registradoPor").value("Carlos"))
				.andExpect(jsonPath("$.detalle.saldo").value(14.0))
				.andExpect(jsonPath("$.detalle.totalPagado").value(10.0));
	}

	@Test
	void conLaMismaClaveElAbonoCuentaUnaVez() throws Exception {
		String cuenta = crearCuenta("Juan", "individual");
		cargoProducto(cuenta, 2);
		for (int i = 0; i < 2; i++) {
			mvc.perform(conJson(carlos, post("/api/v1/cuentas/" + cuenta + "/abonos"), "{\"monto\":10}")
					.header("Idempotency-Key", "abono-clave-1"))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.pago.saldoDespues").value(14.0));
		}
		assertThat(jdbc.queryForObject("SELECT count(*) FROM pago_cuenta", Integer.class)).isEqualTo(1);
	}

	@Test
	void pagarSeleccionadosNuncaCobraMasQueElSaldo() throws Exception {
		String cuenta = crearCuenta("Juan", "individual");
		String a = cargoProducto(cuenta, 1);
		String b = cargoProducto(cuenta, 2);
		abonar(cuenta, "20").andExpect(status().isOk());
		// Debe Q 16 y elige el cargo de Q 24: paga Q 16.
		pagar(cuenta, b, b)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.pago.tipo").value("cargos"))
				.andExpect(jsonPath("$.pago.monto").value(16.0))
				.andExpect(jsonPath("$.pago.cargoIds.length()").value(1))
				.andExpect(jsonPath("$.pago.saldoDespues").value(0.0))
				.andExpect(jsonPath("$.detalle.cargos[0].pagoId").exists());
		pagar(cuenta, b).andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Algún cargo ya estaba pagado"));
		pagar(cuenta, a).andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Esta cuenta no tiene saldo pendiente"));
		String otra = crearCuenta("Pedro", "individual");
		pagar(otra, a).andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Algún cargo no pertenece a esta cuenta"));
	}

	// ─── Lista, resumen y permisos ───

	@Test
	void primeroLasQueDebenConSusDias() throws Exception {
		String juan = crearCuenta("Juan", "individual");
		String escuela = crearCuenta("Escuela", "organizacion");
		cargoProducto(juan, 1);
		jdbc.update("UPDATE cargo SET fecha = fecha - interval '4 days'");
		crearCuenta("Pedro", "individual");
		mvc.perform(con(carlos, get("/api/v1/cuentas")))
				.andExpect(jsonPath("$[0].cuenta.nombre").value("Juan"))
				.andExpect(jsonPath("$[0].saldo").value(12.0))
				.andExpect(jsonPath("$[0].cargosPendientes").value(1))
				.andExpect(jsonPath("$[0].diasDebiendo").value(4))
				.andExpect(jsonPath("$[1].cuenta.nombre").value("Pedro"))
				.andExpect(jsonPath("$[1].diasDebiendo").doesNotExist())
				.andExpect(jsonPath("$[2].cuenta.id").value(escuela));
	}

	@Test
	void paolaSoloLeeYOscarNoEntra() throws Exception {
		String cuenta = crearCuenta("Juan", "individual");
		cargoProducto(cuenta, 2);
		abonar(cuenta, "5").andExpect(status().isOk());

		mvc.perform(con(paola, get("/api/v1/cuentas"))).andExpect(status().isOk());
		mvc.perform(con(paola, get("/api/v1/cuentas/" + cuenta))).andExpect(jsonPath("$.saldo").value(19.0));
		mvc.perform(con(paola, get("/api/v1/cuentas/resumen")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.porCobrar").value(19.0))
				.andExpect(jsonPath("$.cuentasConSaldo").value(1))
				.andExpect(jsonPath("$.fiadoMes").value(24.0))
				.andExpect(jsonPath("$.cobradoMes").value(5.0))
				.andExpect(jsonPath("$.actividad[0].tipo").value("abono"))
				.andExpect(jsonPath("$.actividad[1].detalle").value("2 × Cuaderno"));
		mvc.perform(conJson(paola, post("/api/v1/cuentas"), "{\"nombre\":\"X\",\"grupo\":\"individual\"}"))
				.andExpect(status().isForbidden());
		mvc.perform(con(carlos, get("/api/v1/cuentas/resumen"))).andExpect(status().isForbidden());
		mvc.perform(con(oscar, get("/api/v1/cuentas"))).andExpect(status().isForbidden());
		mvc.perform(con(oscar, get("/api/v1/cuentas/" + cuenta))).andExpect(status().isForbidden());
	}
}
