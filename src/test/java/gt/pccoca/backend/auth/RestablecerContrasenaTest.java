package gt.pccoca.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import gt.pccoca.backend.PruebaApi;
import gt.pccoca.backend.shared.mail.Correo;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class RestablecerContrasenaTest extends PruebaApi {

	private static final String ENVIADO = "Si el correo es válido, te enviamos un mensaje para continuar.";
	private static final String ENLACE_INVALIDO = "El enlace ya no es válido. Pide uno nuevo.";
	private static final Pattern TOKEN = Pattern.compile("/restablecer\\?token=([A-Za-z0-9_-]+)");

	private ResultActions pedirEnlace(String correo) throws Exception {
		return mvc.perform(post("/api/v1/auth/password/forgot").contentType(MediaType.APPLICATION_JSON)
				.content("{\"correo\":\"" + correo + "\"}"));
	}

	private ResultActions restablecer(String token, String nueva) throws Exception {
		return mvc.perform(post("/api/v1/auth/password/reset").contentType(MediaType.APPLICATION_JSON)
				.content("{\"token\":\"" + token + "\",\"nueva\":\"" + nueva + "\",\"confirmar\":\"" + nueva + "\"}"));
	}

	private String tokenDelUltimoCorreo() {
		Correo ultimo = correos.enviados().getLast();
		Matcher m = TOKEN.matcher(ultimo.texto());
		assertThat(m.find()).isTrue();
		return m.group(1);
	}

	@Test
	void paolaRecibeElEnlaceYCreaSuNuevaContrasena() throws Exception {
		pedirEnlace("Paola@PCCoca.com").andExpect(status().isOk()).andExpect(jsonPath("$.mensaje").value(ENVIADO));

		assertThat(correos.enviados()).hasSize(1);
		Correo correo = correos.enviados().getFirst();
		assertThat(correo.para()).isEqualTo("paola@pccoca.com");
		assertThat(correo.texto()).contains("http://localhost:3000/restablecer?token=").contains("Paola");
		String token = tokenDelUltimoCorreo();
		assertThat(token).hasSize(43);
		// En la base solo queda el hash, nunca el token.
		assertThat(jdbc.queryForObject("SELECT count(*) FROM restablecer_contrasena WHERE token_hash = ?",
				Integer.class, token)).isZero();

		restablecer(token, "nueva2026").andExpect(status().isNoContent());

		intentarEntrar("paola", "paola", "nueva2026").andExpect(status().isOk());
		intentarEntrar("paola", "paola", CONTRASENA).andExpect(status().isUnauthorized());
	}

	@Test
	void respondeLoMismoSiElCorreoNoExisteOEsDeUnEmpleado() throws Exception {
		pedirEnlace("nadie@pccoca.com").andExpect(status().isOk()).andExpect(jsonPath("$.mensaje").value(ENVIADO));
		var carlos = usuarios.findByUsuario("carlos").orElseThrow();
		carlos.setCorreo("carlos@pccoca.com");
		usuarios.save(carlos);
		pedirEnlace("carlos@pccoca.com").andExpect(status().isOk()).andExpect(jsonPath("$.mensaje").value(ENVIADO));

		assertThat(correos.enviados()).isEmpty();
	}

	@Test
	void elEnlaceSirveUnaSolaVez() throws Exception {
		pedirEnlace("oscar@pccoca.com");
		String token = tokenDelUltimoCorreo();
		restablecer(token, "nueva2026").andExpect(status().isNoContent());

		restablecer(token, "otra2026x").andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value(ENLACE_INVALIDO));
	}

	@Test
	void pedirOtroEnlaceAnulaElAnterior() throws Exception {
		pedirEnlace("oscar@pccoca.com");
		String primero = tokenDelUltimoCorreo();
		pedirEnlace("oscar@pccoca.com");
		String segundo = tokenDelUltimoCorreo();

		restablecer(primero, "nueva2026").andExpect(status().isConflict());
		restablecer(segundo, "nueva2026").andExpect(status().isNoContent());
	}

	@Test
	void elEnlaceVenceALos30Minutos() throws Exception {
		pedirEnlace("oscar@pccoca.com");
		String token = tokenDelUltimoCorreo();
		jdbc.update("UPDATE restablecer_contrasena SET expires_at = now() - interval '1 second'");

		restablecer(token, "nueva2026").andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value(ENLACE_INVALIDO));
	}

	@Test
	void unTokenInventadoNoSirve() throws Exception {
		restablecer("a".repeat(43), "nueva2026").andExpect(status().isConflict());
		restablecer("corto", "nueva2026").andExpect(status().isBadRequest());
	}

	@Test
	void laNuevaContrasenaCumpleLasReglas() throws Exception {
		pedirEnlace("oscar@pccoca.com");
		String token = tokenDelUltimoCorreo();

		restablecer(token, "solotexto").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fields.nueva").value("Debe llevar al menos un número"));
		restablecer(token, "abc1").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fields.nueva").value("Mínimo 8 caracteres"));
		// El enlace sigue sirviendo después de un intento con una contraseña que no cumple.
		restablecer(token, "nueva2026").andExpect(status().isNoContent());
	}

	@Test
	void restablecerCierraTodasLasSesiones() throws Exception {
		String sesion = entrar("oscar");
		pedirEnlace("oscar@pccoca.com");
		restablecer(tokenDelUltimoCorreo(), "nueva2026").andExpect(status().isNoContent());

		mvc.perform(con(sesion, get("/api/v1/auth/sesion"))).andExpect(status().isUnauthorized());
	}

	@Test
	void masDeTresPedidosPorCorreoEn15MinutosSeBloquean() throws Exception {
		for (int i = 0; i < 3; i++) {
			pedirEnlace("oscar@pccoca.com").andExpect(status().isOk());
		}
		pedirEnlace("oscar@pccoca.com").andExpect(status().isTooManyRequests())
				.andExpect(jsonPath("$.message").value("Ya pediste varios enlaces. Espera 15 minutos e intenta de nuevo."));
		assertThat(correos.enviados()).hasSize(3);
	}

	@Test
	void correoMalEscritoEs400() throws Exception {
		pedirEnlace("no-es-correo").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fields.correo").value("Escribe un correo válido"));
	}
}
