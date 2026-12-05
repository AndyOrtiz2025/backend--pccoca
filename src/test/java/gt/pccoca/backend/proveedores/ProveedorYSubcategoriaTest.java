package gt.pccoca.backend.proveedores;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import gt.pccoca.backend.productos.PruebaProductos;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProveedorYSubcategoriaTest extends PruebaProductos {

	private static final String XELA = """
			{"nombre":"Importadora Xela","nit":"4492019-2","telefono":"77654321","correo":"Ventas@Xela.com",
			 "diasVisita":[5,2],"surte":["libreria","varios"]}
			""";

	private UUID crearProveedor(String token, String datos) throws Exception {
		return UUID.fromString(leer(mvc.perform(conJson(token, post("/api/v1/proveedores"), datos))
				.andExpect(status().isCreated())).get("id").asString());
	}

	@Test
	void creaUnProveedorConSusDatosLimpios() throws Exception {
		mvc.perform(conJson(paola, post("/api/v1/proveedores"), XELA))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.nombre").value("Importadora Xela"))
				.andExpect(jsonPath("$.telefono").value("7765-4321"))
				.andExpect(jsonPath("$.correo").value("ventas@xela.com"))
				.andExpect(jsonPath("$.diasVisita", contains(2, 5)))
				.andExpect(jsonPath("$.surte", contains("libreria", "varios")))
				.andExpect(jsonPath("$.activo").value(true))
				.andExpect(jsonPath("$.contacto").doesNotExist());
	}

	@Test
	void validaYNoRepiteNombres() throws Exception {
		crearProveedor(paola, XELA);
		mvc.perform(conJson(paola, post("/api/v1/proveedores"), XELA.replace("Importadora Xela", "importadora  XELA")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Ya existe \"Importadora Xela\""));
		mvc.perform(conJson(paola, post("/api/v1/proveedores"), "{\"nombre\":\"Otro\",\"nit\":\"abc\",\"surte\":[]}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fields.nit").value("NIT no válido (ej. 4492019-2)"))
				.andExpect(jsonPath("$.fields.surte").value("Elige qué surte"));
	}

	@Test
	void editarBorraLoQueSeDejaVacioYSePuedeInactivar() throws Exception {
		UUID id = crearProveedor(paola, XELA);
		mvc.perform(conJson(paola, patch("/api/v1/proveedores/" + id), "{\"nombre\":\"Xela\",\"surte\":[\"libreria\"]}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.nit").doesNotExist())
				.andExpect(jsonPath("$.surte", contains("libreria")));
		mvc.perform(conJson(paola, post("/api/v1/proveedores/" + id + "/activo"), "{\"activo\":false}"))
				.andExpect(status().isNoContent());
		mvc.perform(con(paola, get("/api/v1/proveedores"))).andExpect(jsonPath("$").isEmpty());
		mvc.perform(con(paola, get("/api/v1/proveedores/resumen")))
				.andExpect(jsonPath("$[0].activo").value(false))
				.andExpect(jsonPath("$[0].totalMes").value(0))
				.andExpect(jsonPath("$[0].comprasMes").value(0));
	}

	@Test
	void elDetalleTraeLosProductosQueSurteDeCadaAdmin() throws Exception {
		UUID xela = crearProveedor(paola, XELA.replace("\"libreria\",\"varios\"", "\"libreria\",\"tecnologia\""));
		crearOk(paola, simple("LIB-0010", "Cuaderno", 3).replace("\"codigo\"", "\"proveedorId\":\"" + xela + "\",\"codigo\""));
		crearOk(oscar, simple("TEC-0001", "USB", 4).replace("libreria", "tecnologia")
				.replace("\"codigo\"", "\"proveedorId\":\"" + xela + "\",\"codigo\""));

		mvc.perform(con(paola, get("/api/v1/proveedores/" + xela)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.proveedor.nombre").value("Importadora Xela"))
				.andExpect(jsonPath("$.compras").isEmpty())
				.andExpect(jsonPath("$.productosQueSurte").value(2))
				.andExpect(jsonPath("$.productos[*].codigo", contains("LIB-0010")))
				.andExpect(jsonPath("$.productos[0].presentacion").value("unidad"))
				.andExpect(jsonPath("$.productos[0].costo").value(7.5))
				.andExpect(jsonPath("$.productos[0].nivel").value("critico"));
		mvc.perform(con(oscar, get("/api/v1/proveedores/productos")))
				.andExpect(jsonPath("$['" + xela + "'][*].codigo", contains("TEC-0001")));
		mvc.perform(con(paola, get("/api/v1/proveedores/" + UUID.randomUUID()))).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Ese proveedor ya no existe"));
	}

	@Test
	void cadaAdminVeLosProveedoresDeSusCategorias() throws Exception {
		UUID xela = crearProveedor(paola, XELA);
		UUID tecno = crearProveedor(oscar, "{\"nombre\":\"TecnoHue\",\"surte\":[\"tecnologia\"]}");
		UUID ambos = crearProveedor(oscar, "{\"nombre\":\"Distribuidora Todo\",\"surte\":[\"libreria\",\"tecnologia\"]}");

		mvc.perform(con(paola, get("/api/v1/proveedores")))
				.andExpect(jsonPath("$[*].nombre", contains("Distribuidora Todo", "Importadora Xela")));
		mvc.perform(con(oscar, get("/api/v1/proveedores/resumen")))
				.andExpect(jsonPath("$[*].nombre", contains("Distribuidora Todo", "TecnoHue")));
		// Lo del otro no existe para él.
		mvc.perform(con(oscar, get("/api/v1/proveedores/" + xela))).andExpect(status().isNotFound());
		mvc.perform(conJson(paola, patch("/api/v1/proveedores/" + tecno), "{\"nombre\":\"X\",\"surte\":[\"libreria\"]}"))
				.andExpect(status().isNotFound());
		mvc.perform(conJson(paola, post("/api/v1/proveedores/" + tecno + "/activo"), "{\"activo\":false}"))
				.andExpect(status().isNotFound());
		mvc.perform(con(paola, get("/api/v1/proveedores/" + ambos))).andExpect(status().isOk());
		// No puede guardar uno que solo surta lo del otro (dejaría de verlo).
		mvc.perform(conJson(paola, post("/api/v1/proveedores"), "{\"nombre\":\"Solo tecno\",\"surte\":[\"tecnologia\"]}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fields.surte").value("Marca al menos una de tus categorías"));
	}

	@Test
	void elEmpleadoNoVeProveedores() throws Exception {
		mvc.perform(con(entrar("carlos"), get("/api/v1/proveedores"))).andExpect(status().isForbidden());
	}

	// ─── Subcategorías ───

	@Test
	void subcategoriasCrearUnirYEliminar() throws Exception {
		crearOk(paola, simple("LIB-0010", "Cuaderno", 1).replace("\"codigo\"", "\"subcategoria\":\"Útiles escolares\",\"codigo\""));
		mvc.perform(conJson(paola, post("/api/v1/subcategorias"),
				"{\"accion\":\"crear\",\"categoria\":\"libreria\",\"nombre\":\"  utiles   escolares \"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Ya existe \"Útiles escolares\""));
		mvc.perform(conJson(paola, post("/api/v1/subcategorias"),
				"{\"accion\":\"crear\",\"categoria\":\"libreria\",\"nombre\":\"Escritura\"}"))
				.andExpect(status().isOk());
		mvc.perform(con(paola, get("/api/v1/subcategorias").param("categoria", "libreria")))
				.andExpect(jsonPath("$[*].nombre", contains("Escritura", "Útiles escolares")))
				.andExpect(jsonPath("$[1].productos").value(1));

		mvc.perform(conJson(paola, post("/api/v1/subcategorias"),
				"{\"accion\":\"eliminar\",\"categoria\":\"libreria\",\"nombre\":\"Útiles escolares\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("\"Útiles escolares\" tiene 1 productos: muévelos o únela con otra primero"));
		// Renombrar a una que ya existe: se unen.
		mvc.perform(conJson(paola, post("/api/v1/subcategorias"),
				"{\"accion\":\"renombrar\",\"categoria\":\"libreria\",\"de\":\"Útiles escolares\",\"a\":\"escritura\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.productosMovidos").value(1));
		mvc.perform(con(paola, get("/api/v1/subcategorias").param("categoria", "libreria")))
				.andExpect(jsonPath("$[*].nombre", contains("Escritura")))
				.andExpect(jsonPath("$[0].productos").value(1));
		mvc.perform(con(oscar, get("/api/v1/subcategorias").param("categoria", "libreria")))
				.andExpect(status().isForbidden());
	}
}
