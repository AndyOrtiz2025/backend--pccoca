package gt.pccoca.backend.compras;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class CompraYReclamoTest extends PruebaCompras {

	// ─── Registrar compra ───

	@Test
	void sumaLoBuenoActualizaElCostoYDejaReclamoPorLoDanado() throws Exception {
		UUID xela = crearProveedor(paola, COMPARTIDO);
		UUID cuaderno = crearOk(paola, simple("LIB-0001", "Cuaderno", 10));

		comprar(paola, compra(xela, hoy(), "FAC-1", linea(cuaderno, "unidad", 20, 2, "8")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.compra.total").value(176.0))
				.andExpect(jsonPath("$.compra.factura").value("FAC-1"))
				.andExpect(jsonPath("$.compra.registradoPor").value("Paola"))
				.andExpect(jsonPath("$.compra.lineas[0].subtotal").value(176.0))
				.andExpect(jsonPath("$.reclamos").value(1))
				.andExpect(jsonPath("$.avisos[0].presentacion").value("unidad"))
				.andExpect(jsonPath("$.avisos[0].antes").value(7.5))
				.andExpect(jsonPath("$.avisos[0].ahora").value(8.0))
				.andExpect(jsonPath("$.avisos[0].precio").value(12.0))
				.andExpect(jsonPath("$.avisos[0].ganancia").value(4.0))
				.andExpect(jsonPath("$.avisos[0].porcentaje").value(33))
				.andExpect(jsonPath("$.avisos[0].anteriores").value(10));

		assertThat(stock(cuaderno)).isEqualTo(30);
		assertThat(jdbc.queryForObject("SELECT costo FROM producto WHERE id = ?", Double.class, cuaderno)).isEqualTo(8.0);
		// Lo que había a Q 7.50 queda como lote anterior (se vende primero).
		assertThat(jdbc.queryForObject("SELECT unidades FROM lote WHERE producto_id = ?", Integer.class, cuaderno))
				.isEqualTo(10);
		// No tenía proveedor: queda con este.
		assertThat(jdbc.queryForObject("SELECT proveedor_id FROM producto WHERE id = ?", UUID.class, cuaderno))
				.isEqualTo(xela);
		assertThat(jdbc.queryForList("SELECT detalle FROM movimiento_inventario WHERE tipo = 'compra'", String.class))
				.containsExactly("Importadora Xela · FAC-1");
		assertThat(jdbc.queryForObject("SELECT cantidad FROM reclamo WHERE estado = 'pendiente'", Integer.class))
				.isEqualTo(2);
	}

	@Test
	void porCajaElCostoDeLaUnidadSaleDelDeLaCaja() throws Exception {
		UUID xela = crearProveedor(paola, COMPARTIDO);
		UUID lapiz = crearOk(paola, enCaja("LIB-0002", "Lápiz", 3, 5));

		comprar(paola, compra(xela, hoy(), null, linea(lapiz, "paquete", 2, 0, "24")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.compra.factura").doesNotExist())
				.andExpect(jsonPath("$.avisos[0].presentacion").value("paquete"))
				.andExpect(jsonPath("$.avisos[0].antes").value(18.0))
				.andExpect(jsonPath("$.avisos[0].precio").value(22.0))
				.andExpect(jsonPath("$.avisos[0].ganancia").value(-2.0))
				.andExpect(jsonPath("$.avisos[0].porcentaje").value(-9));
		assertThat(jdbc.queryForObject("SELECT stock_paquetes FROM producto WHERE id = ?", Integer.class, lapiz))
				.isEqualTo(5);
		assertThat(jdbc.queryForObject("SELECT costo FROM producto WHERE id = ?", Double.class, lapiz)).isEqualTo(2.0);
		assertThat(jdbc.queryForObject("SELECT costo_paquete FROM producto WHERE id = ?", Double.class, lapiz))
				.isEqualTo(24.0);
	}

	@Test
	void unaCompraDeOtroDiaQuedaAMediodia() throws Exception {
		UUID xela = crearProveedor(paola, COMPARTIDO);
		UUID cuaderno = crearOk(paola, simple("LIB-0001", "Cuaderno", 10));
		comprar(paola, compra(xela, haceDias(30), null, linea(cuaderno, "unidad", 1, 0, "7.5")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.compra.fecha").value(haceDias(30) + "T18:00:00Z"))
				.andExpect(jsonPath("$.avisos").isEmpty());
	}

	@Test
	void reglasConLosMensajesDelFront() throws Exception {
		UUID xela = crearProveedor(paola, COMPARTIDO);
		UUID tecno = crearProveedor(oscar, "{\"nombre\":\"TecnoHue\",\"surte\":[\"tecnologia\"]}");
		UUID cuaderno = crearOk(paola, simple("LIB-0001", "Cuaderno", 10));
		UUID usb = crearOk(oscar, simple("TEC-0001", "USB", 4).replace("libreria", "tecnologia"));

		comprar(paola, compra(xela, haceDias(-1), null, linea(cuaderno, "unidad", 1, 0, "7")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("La fecha de recepción no puede ser futura"));
		comprar(paola, compra(xela, haceDias(31), null, linea(cuaderno, "unidad", 1, 0, "7")))
				.andExpect(jsonPath("$.message").value("Solo se pueden registrar compras de los últimos 30 días"));
		comprar(paola, compra(xela, hoy(), null, linea(cuaderno, "unidad", 1, 0, "7"), linea(cuaderno, "unidad", 2, 0, "7")))
				.andExpect(jsonPath("$.message").value("Un producto está repetido en la lista: suma las cantidades"));
		comprar(paola, compra(xela, hoy(), null, linea(cuaderno, "paquete", 1, 0, "7")))
				.andExpect(jsonPath("$.message").value("Cuaderno no se maneja por caja"));
		comprar(paola, compra(xela, hoy(), null, linea(cuaderno, "unidad", 0, 0, "7")))
				.andExpect(jsonPath("$.message").value("Escribe cuántas llegaron"));
		comprar(paola, compra(xela, hoy(), null, linea(cuaderno, "unidad", 1, 0, "7.005")))
				.andExpect(jsonPath("$.message").value("Máximo 2 decimales"));
		// Lo de Oscar no existe para Paola, aunque el proveedor surta de las dos.
		comprar(paola, compra(xela, hoy(), null, linea(usb, "unidad", 1, 0, "50")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Uno de los productos ya no existe"));
		comprar(paola, compra(tecno, hoy(), null, linea(cuaderno, "unidad", 1, 0, "7")))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Ese proveedor ya no existe"));
		mvc.perform(conJson(paola, post("/api/v1/proveedores/" + xela + "/activo"), "{\"activo\":false}"));
		comprar(paola, compra(xela, hoy(), null, linea(cuaderno, "unidad", 1, 0, "7")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Ese proveedor está inactivo"));
		comprar(entrar("carlos"), compra(xela, hoy(), null, linea(cuaderno, "unidad", 1, 0, "7")))
				.andExpect(status().isForbidden());
		assertThat(stock(cuaderno)).isEqualTo(10);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM compra", Integer.class)).isZero();
	}

	@Test
	void conLaMismaClaveSeRegistraUnaSolaVez() throws Exception {
		UUID xela = crearProveedor(paola, COMPARTIDO);
		UUID cuaderno = crearOk(paola, simple("LIB-0001", "Cuaderno", 10));
		String cuerpo = compra(xela, hoy(), null, linea(cuaderno, "unidad", 5, 0, "7.5"));
		for (int i = 0; i < 2; i++) {
			mvc.perform(conJson(paola, post("/api/v1/compras"), cuerpo).header("Idempotency-Key", "compra-clave-1"))
					.andExpect(status().isCreated())
					.andExpect(jsonPath("$.compra.total").value(37.5));
		}
		assertThat(stock(cuaderno)).isEqualTo(15);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM compra", Integer.class)).isEqualTo(1);
	}

	@Test
	void laVentaUsaElCostoDeCadaLote() throws Exception {
		UUID xela = crearProveedor(paola, COMPARTIDO);
		UUID cuaderno = crearOk(paola, simple("LIB-0001", "Cuaderno", 10));
		comprar(paola, compra(xela, hoy(), null, linea(cuaderno, "unidad", 20, 0, "8"))).andExpect(status().isCreated());
		// 10 a Q 7.50 (los de antes) + 2 a Q 8.00 = Q 91 / 12 = Q 7.58.
		mvc.perform(conJson(entrar("carlos"), post("/api/v1/ventas"),
				"{\"lineas\":[{\"productoId\":\"" + cuaderno + "\",\"tipo\":\"venta\",\"presentacion\":\"unidad\",\"cantidad\":12}]}"))
				.andExpect(status().isOk());
		assertThat(jdbc.queryForObject("SELECT costo_unitario FROM linea_comprobante", Double.class)).isEqualTo(7.58);
	}

	// ─── En el proveedor ───

	@Test
	void elProveedorMuestraLoQueCompraCadaAdmin() throws Exception {
		UUID xela = crearProveedor(paola, COMPARTIDO);
		UUID cuaderno = crearOk(paola, simple("LIB-0001", "Cuaderno", 10));
		comprar(paola, compra(xela, hoy(), "FAC-1", linea(cuaderno, "unidad", 20, 2, "8"))).andExpect(status().isCreated());

		mvc.perform(con(paola, get("/api/v1/proveedores/resumen")))
				.andExpect(jsonPath("$[0].totalMes").value(176.0))
				.andExpect(jsonPath("$[0].comprasMes").value(1))
				.andExpect(jsonPath("$[0].reclamosPendientes").value(1))
				.andExpect(jsonPath("$[0].ultimaCompra").exists());
		// Oscar ve el mismo proveedor, pero no las compras de Paola.
		mvc.perform(con(oscar, get("/api/v1/proveedores/resumen")))
				.andExpect(jsonPath("$[0].totalMes").value(0.0))
				.andExpect(jsonPath("$[0].reclamosPendientes").value(0));

		mvc.perform(con(paola, get("/api/v1/proveedores/" + xela)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.comprasAnio").value(1))
				.andExpect(jsonPath("$.productosQueSurte").value(1))
				.andExpect(jsonPath("$.compras[0].lineas[0].nombre").value("Cuaderno"))
				.andExpect(jsonPath("$.compras[0].lineas[0].codigo").value("LIB-0001"))
				.andExpect(jsonPath("$.reclamos[0].nombre").value("Cuaderno"))
				.andExpect(jsonPath("$.reclamos[0].factura").value("FAC-1"))
				.andExpect(jsonPath("$.reclamos[0].estado").value("pendiente"))
				.andExpect(jsonPath("$.productos[0].costo").value(8.0))
				.andExpect(jsonPath("$.productos[0].fecha").exists());
		mvc.perform(con(oscar, get("/api/v1/proveedores/" + xela)))
				.andExpect(jsonPath("$.compras").isEmpty())
				.andExpect(jsonPath("$.reclamos").isEmpty());
	}

	@Test
	void loQueCobranLosDemasProveedores() throws Exception {
		UUID xela = crearProveedor(paola, COMPARTIDO);
		UUID sol = crearProveedor(paola, "{\"nombre\":\"Distribuidora El Sol\",\"surte\":[\"libreria\"]}");
		UUID cuaderno = crearOk(paola, simple("LIB-0001", "Cuaderno", 10));
		comprar(paola, compra(xela, haceDias(2), null, linea(cuaderno, "unidad", 5, 0, "8"))).andExpect(status().isCreated());
		comprar(paola, compra(sol, hoy(), null, linea(cuaderno, "unidad", 5, 0, "7"))).andExpect(status().isCreated());
		mvc.perform(con(paola, get("/api/v1/proveedores/productos")))
				.andExpect(jsonPath("$['" + xela + "'][0].costo").value(8.0))
				.andExpect(jsonPath("$['" + xela + "'][0].otros[0].proveedor").value("Distribuidora El Sol"))
				.andExpect(jsonPath("$['" + xela + "'][0].otros[0].costo").value(7.0));
	}

	// ─── Reclamos ───

	private UUID reclamoPendiente() throws Exception {
		UUID xela = crearProveedor(paola, COMPARTIDO);
		UUID cuaderno = crearOk(paola, simple("LIB-0001", "Cuaderno", 10));
		comprar(paola, compra(xela, hoy(), null, linea(cuaderno, "unidad", 0, 2, "8"))).andExpect(status().isCreated());
		return jdbc.queryForObject("SELECT id FROM reclamo", UUID.class);
	}

	private String resolver(UUID reclamo) {
		return "/api/v1/reclamos/" + reclamo + "/resolver";
	}

	@Test
	void nosRepusieronEntraAlStockUnaSolaVez() throws Exception {
		UUID reclamo = reclamoPendiente();
		UUID cuaderno = jdbc.queryForObject("SELECT producto_id FROM reclamo", UUID.class);
		mvc.perform(conJson(paola, post(resolver(reclamo)), "{\"estado\":\"repuesto\",\"nota\":\"Vinieron el lunes\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.estado").value("repuesto"))
				.andExpect(jsonPath("$.resolucion.por").value("Paola"))
				.andExpect(jsonPath("$.resolucion.nota").value("Vinieron el lunes"));
		assertThat(stock(cuaderno)).isEqualTo(12);
		assertThat(jdbc.queryForList("SELECT detalle FROM movimiento_inventario WHERE tipo = 'reposicion'", String.class))
				.containsExactly("Importadora Xela");
		mvc.perform(conJson(paola, post(resolver(reclamo)), "{\"estado\":\"repuesto\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Ese reclamo ya se resolvió"));
		assertThat(stock(cuaderno)).isEqualTo(12);
	}

	@Test
	void elReembolsoNoPasaDeLoQueCosto() throws Exception {
		UUID reclamo = reclamoPendiente();
		mvc.perform(conJson(paola, post(resolver(reclamo)), "{\"estado\":\"reembolsado\",\"monto\":16.01}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("El reembolso no puede ser mayor a lo que costó (Q 16.00)"));
		mvc.perform(conJson(oscar, post(resolver(reclamo)), "{\"estado\":\"perdida\"}"))
				.andExpect(status().isNotFound());
		mvc.perform(conJson(paola, post(resolver(reclamo)), "{\"estado\":\"reembolsado\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.resolucion.monto").value(16.0));
	}

	@Test
	void unaPerdidaNoEntraAlStock() throws Exception {
		UUID reclamo = reclamoPendiente();
		UUID cuaderno = jdbc.queryForObject("SELECT producto_id FROM reclamo", UUID.class);
		mvc.perform(conJson(paola, post(resolver(reclamo)), "{\"estado\":\"perdida\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.resolucion.monto").doesNotExist());
		assertThat(stock(cuaderno)).isEqualTo(10);
		mvc.perform(conJson(paola, post(resolver(UUID.randomUUID())), "{\"estado\":\"pendiente\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Elige cómo se resolvió"));
	}
}
