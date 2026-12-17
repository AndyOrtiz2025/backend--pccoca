package gt.pccoca.backend.usuarios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import gt.pccoca.backend.PruebaApi;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

class FotoPerfilTest extends PruebaApi {

	/** Una foto PNG mínima (solo importan los primeros bytes). */
	private static final byte[] PNG = { (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4 };

	private ResultActions subir(String token, byte[] foto) throws Exception {
		return mvc.perform(multipart(HttpMethod.PUT, "/api/v1/perfil/foto")
				.file(new MockMultipartFile("foto", "yo.png", "image/png", foto))
				.header("Authorization", "Bearer " + token));
	}

	private int imagenes() {
		return jdbc.queryForObject("SELECT count(*) FROM imagen", Integer.class);
	}

	@Test
	void paolaPoneSuFotoYSaleEnSuPerfilYEnLaSesion() throws Exception {
		String paola = entrar("paola");
		String url = leer(subir(paola, PNG).andExpect(status().isOk())).get("fotoUrl").asString();
		assertThat(url).startsWith("/api/imagenes/");

		mvc.perform(con(paola, get("/api/v1/perfil"))).andExpect(jsonPath("$.fotoUrl").value(url));
		mvc.perform(con(paola, get("/api/v1/auth/sesion"))).andExpect(jsonPath("$.fotoUrl").value(url));
		// La ven todos los que tienen sesión (el empleado la ve en sus comentarios, por ejemplo).
		mvc.perform(con(entrar("carlos"), get("/api/v1/imagenes/" + url.substring("/api/imagenes/".length()))))
				.andExpect(status().isOk())
				.andExpect(content().bytes(PNG));
	}

	@Test
	void cambiarlaBorraLaAnteriorYQuitarlaLaBorraTambien() throws Exception {
		String oscar = entrar("oscar");
		String primera = leer(subir(oscar, PNG).andExpect(status().isOk())).get("fotoUrl").asString();
		String segunda = leer(subir(oscar, PNG).andExpect(status().isOk())).get("fotoUrl").asString();
		assertThat(segunda).isNotEqualTo(primera);
		assertThat(imagenes()).isEqualTo(1);

		mvc.perform(con(oscar, delete("/api/v1/perfil/foto")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fotoUrl").doesNotExist());
		assertThat(imagenes()).isZero();
		mvc.perform(con(oscar, get("/api/v1/auth/sesion"))).andExpect(jsonPath("$.fotoUrl").doesNotExist());
	}

	@Test
	void seRevisaQueSeaUnaFotoDeVerdadYDeHasta2Mb() throws Exception {
		String paola = entrar("paola");
		subir(paola, "no soy una imagen".getBytes())
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("La foto debe ser JPG, PNG o WebP"));
		byte[] grande = new byte[2 * 1024 * 1024 + 1];
		System.arraycopy(PNG, 0, grande, 0, PNG.length);
		subir(paola, grande)
				.andExpect(status().is(413))
				.andExpect(jsonPath("$.message").value("La foto pesa más de 2 MB"));
		assertThat(imagenes()).isZero();
	}

	@Test
	void elEmpleadoNoTieneFoto() throws Exception {
		subir(entrar("carlos"), PNG).andExpect(status().isForbidden());
		assertThat(imagenes()).isZero();
	}
}
