package gt.pccoca.backend.inventario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import gt.pccoca.backend.productos.PruebaProductos;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

class StockYPreciosTest extends PruebaProductos {

	private String abrir(int cantidad) {
		return "{\"cantidad\":" + cantidad + "}";
	}

	// ─── Abrir cajas ───

	@Test
	void abrirCajasPasaLasUnidadesASueltasYQuedaEnElHistorial() throws Exception {
		UUID lapiz = crearOk(paola, enCaja("LIB-0020", "Lápiz Mongol", 3, 5));

		mvc.perform(conJson(entrar("carlos"), post("/api/v1/productos/" + lapiz + "/abrir-paquete"), abrir(2)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.disponibilidad.sinPaquetes").value(false))
				.andExpect(jsonPath("$.costo").doesNotExist());

		mvc.perform(con(paola, get("/api/v1/productos/" + lapiz + "/historial")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].tipo").value("abrir_paquete"))
				.andExpect(jsonPath("$[0].cambio.unidades").value(24))
				.andExpect(jsonPath("$[0].cambio.paquetes").value(-2))
				.andExpect(jsonPath("$[0].despues.unidades").value(29))
				.andExpect(jsonPath("$[0].despues.paquetes").value(1))
				.andExpect(jsonPath("$[0].registradoPor").value("Carlos"));
	}

	@Test
	void abrirDeMasDiceCuantasQuedanSoloAPaolaYOscar() throws Exception {
		UUID lapiz = crearOk(paola, enCaja("LIB-0020", "Lápiz Mongol", 1, 0));

		mvc.perform(conJson(paola, post("/api/v1/productos/" + lapiz + "/abrir-paquete"), abrir(3)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Solo queda 1 cerrado para abrir"));
		mvc.perform(conJson(entrar("carlos"), post("/api/v1/productos/" + lapiz + "/abrir-paquete"), abrir(3)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("No hay tantas cajas cerradas, prueba con menos"));
	}

	@Test
	void unProductoSimpleNoTieneCajas() throws Exception {
		UUID cuaderno = crearOk(paola, simple("LIB-0010", "Cuaderno", 5));
		mvc.perform(conJson(paola, post("/api/v1/productos/" + cuaderno + "/abrir-paquete"), abrir(1)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Este producto no se vende por paquete"));
	}

	/** Dos personas abren la última caja al mismo tiempo: solo una lo logra. */
	@Test
	void dosAbrenLaUltimaCajaAlMismoTiempoYSoloUnaPuede() throws Exception {
		UUID lapiz = crearOk(paola, enCaja("LIB-0020", "Lápiz Mongol", 1, 0));
		String carlos = entrar("carlos");
		String ana = entrar("ana");
		CountDownLatch salida = new CountDownLatch(1);
		List<Future<Integer>> resultados = new ArrayList<>();
		try (ExecutorService hilos = Executors.newFixedThreadPool(2)) {
			for (String token : new String[] { carlos, ana }) {
				resultados.add(hilos.submit(() -> {
					salida.await();
					return mvc.perform(conJson(token, post("/api/v1/productos/" + lapiz + "/abrir-paquete"), abrir(1)))
							.andReturn().getResponse().getStatus();
				}));
			}
			salida.countDown();
		}
		List<Integer> codigos = new ArrayList<>();
		for (Future<Integer> r : resultados) {
			codigos.add(r.get());
		}
		assertThat(codigos).containsExactlyInAnyOrder(200, 409);
		assertThat(jdbc.queryForObject("SELECT stock_paquetes FROM producto WHERE id = ?", Integer.class, lapiz)).isZero();
		assertThat(jdbc.queryForObject("SELECT stock_sueltas FROM producto WHERE id = ?", Integer.class, lapiz)).isEqualTo(12);
	}

	// ─── Mermas ───

	@Test
	void laMermaDescuentaYQuedaConSuMotivo() throws Exception {
		UUID cuaderno = crearOk(paola, simple("LIB-0010", "Cuaderno", 10));

		mvc.perform(conJson(paola, post("/api/v1/productos/" + cuaderno + "/merma"),
				"{\"presentacion\":\"unidad\",\"cantidad\":3,\"motivo\":\"Humedad\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.stock.disponible").value(7));
		mvc.perform(con(paola, get("/api/v1/productos/" + cuaderno + "/historial")))
				.andExpect(jsonPath("$[0].tipo").value("merma"))
				.andExpect(jsonPath("$[0].detalle").value("Humedad"))
				.andExpect(jsonPath("$[0].cambio.unidades").value(-3))
				.andExpect(jsonPath("$[0].despues.unidades").value(7));
		assertThat(jdbc.queryForObject("SELECT costo_unitario FROM movimiento_inventario", Double.class)).isEqualTo(7.5);
	}

	@Test
	void mermaConMensajesDelFront() throws Exception {
		UUID cuaderno = crearOk(paola, simple("LIB-0010", "Cuaderno", 2));
		mvc.perform(conJson(paola, post("/api/v1/productos/" + cuaderno + "/merma"),
				"{\"presentacion\":\"unidad\",\"cantidad\":3,\"motivo\":\"Humedad\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("No hay suficiente stock"));
		mvc.perform(conJson(paola, post("/api/v1/productos/" + cuaderno + "/merma"),
				"{\"presentacion\":\"paquete\",\"cantidad\":1,\"motivo\":\"Humedad\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Este producto no se maneja por paquete"));
		mvc.perform(conJson(paola, post("/api/v1/productos/" + cuaderno + "/merma"),
				"{\"presentacion\":\"unidad\",\"cantidad\":1,\"motivo\":\"\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fields.motivo").value("Escribe el motivo (ej. dañado, vencido, humedad)"));
		UUID lapiz = crearOk(paola, enCaja("LIB-0020", "Lápiz", 1, 0));
		mvc.perform(conJson(paola, post("/api/v1/productos/" + lapiz + "/merma"),
				"{\"presentacion\":\"unidad\",\"cantidad\":1,\"motivo\":\"Roto\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("No alcanzan las unidades sueltas. Abre un nuevo paquete desde el producto."));
		mvc.perform(conJson(entrar("carlos"), post("/api/v1/productos/" + cuaderno + "/merma"),
				"{\"presentacion\":\"unidad\",\"cantidad\":1,\"motivo\":\"Roto\"}"))
				.andExpect(status().isForbidden());
	}

	// ─── Lotes y precio programado ───

	@Test
	void elPrecioProgramadoEntraCuandoSeAcabanLasUnidadesAnteriores() throws Exception {
		UUID cuaderno = crearOk(paola, simple("LIB-0010", "Cuaderno", 10));
		// 4 unidades de una compra anterior a Q 6.00 (las compras llegan en el PR 5).
		jdbc.update("INSERT INTO lote (producto_id, orden, unidades, costo) VALUES (?, 0, 4, 6.00)", cuaderno);

		mvc.perform(conJson(paola, post("/api/v1/productos/" + cuaderno + "/precio"),
				"{\"presentacion\":\"unidad\",\"precio\":14,\"cuando\":\"al_acabarse\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.programado").value(true))
				.andExpect(jsonPath("$.producto.precio").value(12.0))
				.andExpect(jsonPath("$.producto.precioProgramado.precio").value(14.0))
				.andExpect(jsonPath("$.producto.precioProgramado.por").value("Paola"));

		// Salen 5: 4 del lote viejo (Q 6) y 1 al costo actual (Q 7.50) → costo promedio Q 6.30.
		mvc.perform(conJson(paola, post("/api/v1/productos/" + cuaderno + "/merma"),
				"{\"presentacion\":\"unidad\",\"cantidad\":5,\"motivo\":\"Mojados\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.precio").value(14.0))
				.andExpect(jsonPath("$.precioProgramado").doesNotExist())
				.andExpect(jsonPath("$.lotes").doesNotExist());
		assertThat(jdbc.queryForObject("SELECT costo_unitario FROM movimiento_inventario", Double.class)).isEqualTo(6.3);
	}

	@Test
	void sinUnidadesAnterioresElPrecioEntraDeUnaVez() throws Exception {
		UUID cuaderno = crearOk(paola, simple("LIB-0010", "Cuaderno", 10));
		mvc.perform(conJson(paola, post("/api/v1/productos/" + cuaderno + "/precio"),
				"{\"presentacion\":\"unidad\",\"precio\":13,\"cuando\":\"al_acabarse\"}"))
				.andExpect(jsonPath("$.programado").value(false))
				.andExpect(jsonPath("$.producto.precio").value(13.0));
	}

	@Test
	void cambiarPrecioAhoraYQuitarElProgramado() throws Exception {
		UUID cuaderno = crearOk(paola, simple("LIB-0010", "Cuaderno", 10)
				.replace("\"precio\":12", "\"precio\":12,\"mayoreo\":{\"desde\":6,\"precio\":10}"));
		mvc.perform(conJson(paola, post("/api/v1/productos/" + cuaderno + "/precio"),
				"{\"presentacion\":\"unidad\",\"precio\":9}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value(
						"El mayoreo (Q 10.00) debe quedar más barato que el precio. Cámbialo desde Editar producto."));
		mvc.perform(conJson(paola, post("/api/v1/productos/" + cuaderno + "/precio"),
				"{\"presentacion\":\"unidad\",\"precio\":12.5}"))
				.andExpect(jsonPath("$.programado").value(false))
				.andExpect(jsonPath("$.producto.precio").value(12.5));

		jdbc.update("INSERT INTO lote (producto_id, orden, unidades, costo) VALUES (?, 0, 4, 6.00)", cuaderno);
		mvc.perform(conJson(paola, post("/api/v1/productos/" + cuaderno + "/precio"),
				"{\"presentacion\":\"unidad\",\"precio\":15,\"cuando\":\"al_acabarse\"}"))
				.andExpect(jsonPath("$.programado").value(true));
		mvc.perform(con(paola, delete("/api/v1/productos/" + cuaderno + "/precio")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.precio").value(12.5))
				.andExpect(jsonPath("$.precioProgramado").doesNotExist());
	}

	// ─── Inventario ───

	@Test
	void inventarioConTotalesYMermasDelMes() throws Exception {
		crearOk(paola, simple("LIB-0010", "Cuaderno", 10));
		UUID lapiz = crearOk(paola, enCaja("LIB-0020", "Lápiz", 2, 5));
		crearOk(paola, simple("LIB-0030", "Borrador", 0));
		crearOk(oscar, simple("TEC-0001", "USB", 4).replace("libreria", "tecnologia"));
		mvc.perform(conJson(paola, post("/api/v1/productos/" + lapiz + "/merma"),
				"{\"presentacion\":\"paquete\",\"cantidad\":1,\"motivo\":\"Caja mojada\"}"))
				.andExpect(status().isOk());

		mvc.perform(con(paola, get("/api/v1/inventario")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.dueno").value("paola"))
				.andExpect(jsonPath("$.filas[*].codigo", contains("LIB-0030", "LIB-0010", "LIB-0020")))
				// Lápiz: 1 caja de 12 + 5 sueltas = 17 unidades.
				.andExpect(jsonPath("$.filas[2].unidades").value(17))
				.andExpect(jsonPath("$.filas[2].detalle").value("1 caja + 5 sueltas"))
				.andExpect(jsonPath("$.unidades").value(27))
				.andExpect(jsonPath("$.conteo.agotado").value(1))
				.andExpect(jsonPath("$.mermas.lista[0].nombre").value("Lápiz"))
				.andExpect(jsonPath("$.mermas.lista[0].motivo").value("Caja mojada"))
				.andExpect(jsonPath("$.mermas.valor").value(22.0));
		mvc.perform(con(oscar, get("/api/v1/inventario"))).andExpect(jsonPath("$.filas[*].codigo", contains("TEC-0001")));
		mvc.perform(con(entrar("carlos"), get("/api/v1/inventario"))).andExpect(status().isForbidden());
	}
}
