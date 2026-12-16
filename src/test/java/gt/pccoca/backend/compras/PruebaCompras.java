package gt.pccoca.backend.compras;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import gt.pccoca.backend.productos.PruebaProductos;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.springframework.test.web.servlet.ResultActions;

/** Ayudas para proveedores, compras y pedidos por HTTP. */
public abstract class PruebaCompras extends PruebaProductos {

	/** Surte Librería y Tecnología: lo ven Paola y Oscar. */
	protected static final String COMPARTIDO = """
			{"nombre":"Importadora Xela","surte":["libreria","tecnologia"]}
			""";

	protected static String hoy() {
		return LocalDate.now(ZoneId.of("America/Guatemala")).toString();
	}

	protected static String haceDias(int dias) {
		return LocalDate.now(ZoneId.of("America/Guatemala")).minusDays(dias).toString();
	}

	protected UUID crearProveedor(String token, String datos) throws Exception {
		return UUID.fromString(leer(mvc.perform(conJson(token, post("/api/v1/proveedores"), datos))
				.andExpect(status().isCreated())).get("id").asString());
	}

	protected static String linea(UUID producto, String presentacion, int buenas, int danadas, String costo) {
		return """
				{"productoId":"%s","presentacion":"%s","cantidad":%d,"danadas":%d,"costoUnitario":%s,"motivoDano":"Mojados"}
				""".formatted(producto, presentacion, buenas, danadas, costo);
	}

	protected static String compra(UUID proveedor, String fecha, String factura, String... lineas) {
		return """
				{"proveedorId":"%s","fecha":"%s"%s,"lineas":[%s]}
				""".formatted(proveedor, fecha, factura == null ? "" : ",\"factura\":\"" + factura + "\"",
				String.join(",", lineas));
	}

	protected ResultActions comprar(String token, String cuerpo) throws Exception {
		return mvc.perform(conJson(token, post("/api/v1/compras"), cuerpo));
	}

	protected int stock(UUID producto) {
		return jdbc.queryForObject("SELECT stock_disponible FROM producto WHERE id = ?", Integer.class, producto);
	}
}
