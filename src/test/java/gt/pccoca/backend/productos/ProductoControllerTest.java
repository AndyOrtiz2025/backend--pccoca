package gt.pccoca.backend.productos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProductoControllerTest extends PruebaProductos {

	@Test
	void paolaCreaUnProductoSimple() throws Exception {
		crear(paola, simple("LIB-0010", "Cuaderno espiral", 40))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.codigo").value("LIB-0010"))
				.andExpect(jsonPath("$.codigoBarras").value("LIB-0010"))
				.andExpect(jsonPath("$.categoria").value("libreria"))
				.andExpect(jsonPath("$.precio").value(12.0))
				.andExpect(jsonPath("$.costo").value(7.5))
				.andExpect(jsonPath("$.stock.tipo").value("simple"))
				.andExpect(jsonPath("$.stock.disponible").value(40))
				.andExpect(jsonPath("$.alerta.medio").value(20))
				.andExpect(jsonPath("$.activo").value(true))
				.andExpect(jsonPath("$.fraccionable").doesNotExist());
	}

	@Test
	void elCostoEsObligatorio() throws Exception {
		crear(paola, simple("LIB-0010", "Cuaderno", 1).replace("\"costo\":7.5,", ""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fields.costo").value("Escribe el costo"));
		crear(paola, enCaja("LIB-0011", "Lápiz", 1, 0).replace("\"costoPaquete\":18,", ""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fields['fraccionable.costoPaquete']").value("Escribe el costo por paquete"));
	}

	@Test
	void enCajaElCostoPorUnidadSaleDelDeLaCaja() throws Exception {
		crear(paola, enCaja("LIB-0020", "Lápiz Mongol", 5, 9))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.costo").value(1.5))
				.andExpect(jsonPath("$.fraccionable.costoPaquete").value(18.0))
				.andExpect(jsonPath("$.fraccionable.precioPaquete").value(22.0))
				.andExpect(jsonPath("$.fraccionable.codigoBarrasPaquete").value("LIB-0020-P"))
				.andExpect(jsonPath("$.stock.tipo").value("fraccionable"))
				.andExpect(jsonPath("$.stock.paquetes").value(5))
				.andExpect(jsonPath("$.stock.sueltas").value(9));
	}

	@Test
	void siLaCajaNoSeVendeNoLlevaPrecioNiCodigoDeCaja() throws Exception {
		String resistol = enCaja("LIB-0021", "Resistol", 2, 0).replace("\"vendeCaja\":true", "\"vendeCaja\":false");
		crear(paola, resistol)
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.fraccionable.vendeCaja").value(false))
				.andExpect(jsonPath("$.fraccionable.precioPaquete").value(0))
				.andExpect(jsonPath("$.fraccionable.codigoBarrasPaquete").doesNotExist());
	}

	@Test
	void validaComoElFront() throws Exception {
		crear(paola, simple("LIB-0010", "Cuaderno", 1).replace("\"precio\":12", "\"precio\":12,\"mayoreo\":{\"desde\":6,\"precio\":15}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fields['mayoreo.precio']").value("El precio de mayoreo debe ser menor al precio normal"));
		crear(paola, simple("TEC-0010", "Cuaderno", 1))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fields.codigo").value("En esta categoría el código empieza con LIB-"));
		crear(paola, simple("VAR-0001", "Pilas", 1).replace("libreria", "varios").replace("\"aplicaConsumoInterno\":false",
				"\"aplicaConsumoInterno\":true"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fields.aplicaConsumoInterno").value("Productos Varios no aplica a consumo interno"));
		crear(paola, simple("LIB-0010", "Cuaderno", 1).replace("\"bajo\":7,\"medio\":20", "\"bajo\":20,\"medio\":20"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fields['alerta.medio']").value("El stock medio debe ser mayor que el stock bajo"));
		crear(paola, simple("LIB-0010", "Cuaderno", 1).replace("\"precio\":12", "\"precio\":12.555"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fields.precio").value("El precio: máximo 2 decimales"));
	}

	@Test
	void cadaAdminSoloLoSuyo() throws Exception {
		crear(oscar, simple("LIB-0010", "Cuaderno", 1)).andExpect(status().isForbidden());
		mvc.perform(con(oscar, get("/api/v1/productos").param("categoria", "libreria"))).andExpect(status().isForbidden());

		UUID cuaderno = crearOk(paola, simple("LIB-0010", "Cuaderno", 1));
		// Lo de Paola, para Oscar, no existe.
		editar(oscar, cuaderno, simple("LIB-0010", "Cuaderno", 1), null, "").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Ese producto ya no existe"));
		mvc.perform(conJson(oscar, post("/api/v1/productos/" + cuaderno + "/activo"), "{\"activo\":false}"))
				.andExpect(status().isNotFound());
		mvc.perform(con(oscar, get("/api/v1/productos/" + cuaderno + "/historial"))).andExpect(status().isNotFound());
	}

	@Test
	void elEmpleadoVeElCatalogoSinCostoNiCantidades() throws Exception {
		crearOk(paola, enCaja("LIB-0020", "Lápiz Mongol", 5, 0));
		UUID apagado = crearOk(paola, simple("LIB-0030", "Borrador viejo", 3));
		mvc.perform(conJson(paola, post("/api/v1/productos/" + apagado + "/activo"), "{\"activo\":false}"))
				.andExpect(status().isOk());
		String carlos = entrar("carlos");

		mvc.perform(con(carlos, get("/api/v1/productos/venta")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].codigo", contains("LIB-0020")))
				.andExpect(jsonPath("$[0].costo").doesNotExist())
				.andExpect(jsonPath("$[0].stock").doesNotExist())
				.andExpect(jsonPath("$[0].alerta").doesNotExist())
				.andExpect(jsonPath("$[0].fraccionable.costoPaquete").doesNotExist())
				.andExpect(jsonPath("$[0].disponibilidad.nivel").value("ok"))
				.andExpect(jsonPath("$[0].disponibilidad.agotado").value(false))
				.andExpect(jsonPath("$[0].disponibilidad.sinSueltas").value(true))
				.andExpect(jsonPath("$[0].disponibilidad.sinPaquetes").value(false));
		mvc.perform(con(carlos, get("/api/v1/productos").param("categoria", "libreria"))).andExpect(status().isForbidden());
	}

	@Test
	void losCodigosNoSeRepitenEnTodoElCatalogo() throws Exception {
		crearOk(paola, enCaja("LIB-0020", "Lápiz Mongol", 1, 0));
		crear(paola, simple("LIB-0020", "Otro", 1)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("El código LIB-0020 ya es de \"Lápiz Mongol\""));
		crear(paola, simple("LIB-0021", "Otro", 1).replace("\"codigo\"", "\"codigoBarras\":\"LIB-0020-P\",\"codigo\""))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Ese código de barras ya es de \"Lápiz Mongol\""));
	}

	@Test
	void avisaDeNombresParecidosYDejaGuardarSiConfirman() throws Exception {
		crearOk(paola, simple("LIB-0010", "Cuaderno espiral", 1));

		crear(paola, simple("LIB-0011", "Cuaderno espirai", 1)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("NOMBRE_PARECIDO"))
				.andExpect(jsonPath("$.message").value("Hay productos con un nombre parecido"))
				.andExpect(jsonPath("$.parecidos[0].codigo").value("LIB-0010"))
				.andExpect(jsonPath("$.parecidos[0].igual").value(false));
		crear(paola, simple("LIB-0011", "cuaderno  ESPIRAL", 1)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Ya existe un producto con ese nombre: \"Cuaderno espiral\" (LIB-0010)"));

		crear(paola, simple("LIB-0011", "Cuaderno espirai", 1), null, "?confirmado=1").andExpect(status().isCreated());
	}

	@Test
	void sugiereElSiguienteCodigo() throws Exception {
		mvc.perform(con(paola, get("/api/v1/productos/sugerir-codigo").param("categoria", "varios")))
				.andExpect(jsonPath("$.codigo").value("VAR-0001"));
		crearOk(paola, simple("LIB-0007", "Cuaderno", 1));
		mvc.perform(con(paola, get("/api/v1/productos/sugerir-codigo").param("categoria", "libreria")))
				.andExpect(jsonPath("$.codigo").value("LIB-0008"));
	}

	@Test
	void editarNoTocaElStockNiCambiaLaCategoriaNiElTipo() throws Exception {
		UUID id = crearOk(paola, simple("LIB-0010", "Cuaderno", 40));

		editar(paola, id, simple("LIB-0010", "Cuaderno grande", 999).replace("\"precio\":12", "\"precio\":15"), null, "")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.nombre").value("Cuaderno grande"))
				.andExpect(jsonPath("$.precio").value(15.0))
				.andExpect(jsonPath("$.stock.disponible").value(40));
		editar(paola, id, simple("VAR-0010", "Cuaderno", 1).replace("libreria", "varios"), null, "")
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("La categoría de un producto no se cambia"));
		editar(paola, id, enCaja("LIB-0010", "Cuaderno", 1, 0), null, "").andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("No se puede cambiar si es fraccionable después de crearlo"));
	}

	@Test
	void laFotoSeRevisaPorSuContenidoYSePuedeQuitar() throws Exception {
		crear(paola, simple("LIB-0010", "Cuaderno", 1), "no soy una imagen".getBytes(), "")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("La foto debe ser JPG, PNG o WebP"));

		var creado = leer(crear(paola, simple("LIB-0010", "Cuaderno", 1), PNG, "").andExpect(status().isCreated()));
		String url = creado.get("imagenUrl").asString();
		assertThat(url).startsWith("/api/imagenes/");
		String carlos = entrar("carlos");
		mvc.perform(con(carlos, get("/api/v1/imagenes/" + url.substring("/api/imagenes/".length()))))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Type", "image/png"))
				.andExpect(header().string("X-Content-Type-Options", "nosniff"))
				.andExpect(content().bytes(PNG));

		UUID id = UUID.fromString(creado.get("id").asString());
		editar(paola, id, simple("LIB-0010", "Cuaderno", 1), null, "?quitarFoto=1")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.imagenUrl").doesNotExist());
		assertThat(jdbc.queryForObject("SELECT count(*) FROM imagen", Integer.class)).isZero();
	}

	@Test
	void desactivarYReactivar() throws Exception {
		UUID id = crearOk(paola, simple("LIB-0010", "Cuaderno", 1));
		mvc.perform(conJson(paola, post("/api/v1/productos/" + id + "/activo"), "{\"activo\":false}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.activo").value(false));
		mvc.perform(con(paola, get("/api/v1/productos").param("categoria", "libreria")))
				.andExpect(jsonPath("$[0].activo").value(false));
	}

	@Test
	void unProveedorQueNoExisteNoSePuedeAsignar() throws Exception {
		crear(paola, simple("LIB-0010", "Cuaderno", 1).replace("\"codigo\"", "\"proveedorId\":\"" + UUID.randomUUID()
				+ "\",\"codigo\"")).andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Ese proveedor no existe"));
	}
}
