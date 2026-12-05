package gt.pccoca.backend.productos;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import gt.pccoca.backend.PruebaApi;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

/** Ayudas para crear y editar productos por HTTP (multipart, como lo manda el BFF). */
public abstract class PruebaProductos extends PruebaApi {

	/** Una foto PNG mínima (solo importan los primeros bytes). */
	protected static final byte[] PNG = { (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4 };

	protected String paola;
	protected String oscar;

	@BeforeEach
	void entrarAdmins() throws Exception {
		paola = entrar("paola");
		oscar = entrar("oscar");
	}

	/** Producto simple de Librería con costo. */
	protected static String simple(String codigo, String nombre, int stock) {
		return """
				{"nombre":"%s","codigo":"%s","categoria":"libreria","precio":12,"costo":7.5,
				 "aplicaConsumoInterno":false,"stockInicial":%d,"alerta":{"bajo":7,"medio":20}}
				""".formatted(nombre, codigo, stock);
	}

	/** Producto en caja de 12 que también se vende por caja. */
	protected static String enCaja(String codigo, String nombre, int cajas, int sueltas) {
		return """
				{"nombre":"%s","codigo":"%s","categoria":"libreria","precio":2,"aplicaConsumoInterno":false,
				 "fraccionable":{"unidadesPorPaquete":12,"nombrePaquete":"Caja","vendeCaja":true,"precioPaquete":22,
				   "costoPaquete":18,"codigoBarrasPaquete":"%s-P"},
				 "stockInicial":%d,"sueltasIniciales":%d,"alerta":{"bajo":7,"medio":20}}
				""".formatted(nombre, codigo, codigo, cajas, sueltas);
	}

	protected ResultActions crear(String token, String datos) throws Exception {
		return crear(token, datos, null, "");
	}

	protected ResultActions crear(String token, String datos, byte[] foto, String consulta) throws Exception {
		MockMultipartHttpServletRequestBuilder peticion = multipart("/api/v1/productos" + consulta);
		peticion.file(new MockMultipartFile("datos", "", MediaType.APPLICATION_JSON_VALUE,
				datos.getBytes(StandardCharsets.UTF_8)));
		if (foto != null) {
			peticion.file(new MockMultipartFile("foto", "foto.png", "image/png", foto));
		}
		return mvc.perform(peticion.header("Authorization", "Bearer " + token));
	}

	protected ResultActions editar(String token, UUID id, String datos, byte[] foto, String consulta)
			throws Exception {
		MockMultipartHttpServletRequestBuilder peticion = multipart(HttpMethod.PATCH,
				"/api/v1/productos/" + id + consulta);
		peticion.file(new MockMultipartFile("datos", "", MediaType.APPLICATION_JSON_VALUE,
				datos.getBytes(StandardCharsets.UTF_8)));
		if (foto != null) {
			peticion.file(new MockMultipartFile("foto", "foto.png", "image/png", foto));
		}
		return mvc.perform(peticion.header("Authorization", "Bearer " + token));
	}

	/** Crea y devuelve el id. */
	protected UUID crearOk(String token, String datos) throws Exception {
		return UUID.fromString(leer(crear(token, datos).andExpect(status().isCreated())).get("id").asString());
	}
}
