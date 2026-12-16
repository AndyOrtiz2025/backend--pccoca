package gt.pccoca.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import gt.pccoca.backend.PruebaApi;
import gt.pccoca.backend.usuarios.entity.EstadoUsuario;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class AuthControllerTest extends PruebaApi {

	private static final String INCORRECTO = "Usuario o contraseña incorrectos";
	private static final String DEMASIADOS = "Demasiados intentos. Espera 15 minutos e intenta de nuevo.";

	// ─── Entrar ─────────────────────────────────────────────

	@Test
	void entraConPerfilUsuarioYContrasenaCorrectos() throws Exception {
		var cuerpo = leer(intentarEntrar("empleado", "carlos", CONTRASENA)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.token").isString())
				.andExpect(jsonPath("$.expiresAt").isString()));

		Instant vence = Instant.parse(cuerpo.get("expiresAt").asString());
		assertThat(vence).isBetween(Instant.now().plus(7, ChronoUnit.HOURS).plus(59, ChronoUnit.MINUTES),
				Instant.now().plus(8, ChronoUnit.HOURS).plusSeconds(5));
		assertThat(usuarios.findByUsuario("carlos").orElseThrow().getUltimoIngreso()).isNotNull();
	}

	@Test
	void elUsuarioNoDistingueMayusculasNiEspacios() throws Exception {
		intentarEntrar("empleado", "  Carlos ", CONTRASENA).andExpect(status().isOk());
	}

	@Test
	void cualquierFalloRespondeLoMismo() throws Exception {
		// Contraseña mala, usuario que no existe, perfil equivocado y desactivado: mismo 401.
		intentarEntrar("empleado", "carlos", "otra-cosa-1").andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").value(INCORRECTO));
		intentarEntrar("empleado", "nadie", CONTRASENA).andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").value(INCORRECTO));
		intentarEntrar("paola", "carlos", CONTRASENA).andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").value(INCORRECTO));
		cambiarEstado("ana", EstadoUsuario.INACTIVO);
		intentarEntrar("empleado", "ana", CONTRASENA).andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").value(INCORRECTO));
		cambiarEstado("ana", EstadoUsuario.ELIMINADO);
		intentarEntrar("empleado", "ana", CONTRASENA).andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").value(INCORRECTO));
	}

	@Test
	void unaContrasenaDeMasDe72BytesNoRompeNada() throws Exception {
		intentarEntrar("empleado", "carlos", "ñ".repeat(40)).andExpect(status().isUnauthorized());
	}

	@Test
	void alQuintoFalloElUsuarioQuedaBloqueado15Minutos() throws Exception {
		for (int i = 0; i < 5; i++) {
			intentarEntrar("empleado", "carlos", "mala-1234").andExpect(status().isUnauthorized());
		}
		// Ni con la contraseña correcta.
		intentarEntrar("empleado", "carlos", CONTRASENA).andExpect(status().isTooManyRequests())
				.andExpect(jsonPath("$.message").value(DEMASIADOS));
		assertThat(usuarios.findByUsuario("carlos").orElseThrow().getBloqueadoHasta()).isAfter(Instant.now());
		// Los demás sí pueden entrar.
		intentarEntrar("empleado", "ana", CONTRASENA).andExpect(status().isOk());
	}

	@Test
	void unUsuarioQueNoExisteTambienSeBloqueaParaNoRevelarNada() throws Exception {
		for (int i = 0; i < 5; i++) {
			intentarEntrar("empleado", "nadie", "mala-1234").andExpect(status().isUnauthorized());
		}
		intentarEntrar("empleado", "nadie", "mala-1234").andExpect(status().isTooManyRequests());
	}

	@Test
	void entrarBienBorraLosFallosAnteriores() throws Exception {
		for (int i = 0; i < 4; i++) {
			intentarEntrar("empleado", "carlos", "mala-1234");
		}
		intentarEntrar("empleado", "carlos", CONTRASENA).andExpect(status().isOk());
		assertThat(usuarios.findByUsuario("carlos").orElseThrow().getIntentosFallidos()).isZero();
	}

	@Test
	void demasiadosFallosDesdeLaMismaRedTambienSeBloquean() throws Exception {
		for (int i = 0; i < 20; i++) {
			// Inventar la primera IP de la lista no sirve para brincarse el límite: cuenta la última.
			mvc.perform(post("/api/v1/auth/login").header("X-Forwarded-For", "10.0.0." + i + ", 200.1.2.3")
					.contentType(MediaType.APPLICATION_JSON)
					.content("{\"perfil\":\"empleado\",\"usuario\":\"usuario" + i + "\",\"password\":\"x\"}"));
		}
		mvc.perform(post("/api/v1/auth/login").header("X-Forwarded-For", "200.1.2.3")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"perfil\":\"empleado\",\"usuario\":\"carlos\",\"password\":\"" + CONTRASENA + "\"}"))
				.andExpect(status().isTooManyRequests());
		// Desde otra red sí entra.
		intentarEntrar("empleado", "carlos", CONTRASENA).andExpect(status().isOk());
	}

	@Test
	void sinDatosEs400() throws Exception {
		mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
	}

	// ─── La sesión ──────────────────────────────────────────

	@Test
	void conElTokenSeVeLaSesionConElNombreAlDia() throws Exception {
		String token = entrar("paola");
		var paola = usuarios.findByUsuario("paola").orElseThrow();
		paola.setNombre("Paola Coca");
		usuarios.save(paola);

		mvc.perform(con(token, get("/api/v1/auth/sesion")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.usuario").value("paola"))
				.andExpect(jsonPath("$.nombre").value("Paola Coca"))
				.andExpect(jsonPath("$.rol").value("paola"));
	}

	@Test
	void sinTokenOConTokenFalsoEs401() throws Exception {
		mvc.perform(get("/api/v1/auth/sesion")).andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		mvc.perform(con("no.es.un.token", get("/api/v1/auth/sesion"))).andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
	}

	@Test
	void despuesDeSalirElTokenYaNoSirve() throws Exception {
		String token = entrar("carlos");
		mvc.perform(con(token, post("/api/v1/auth/logout"))).andExpect(status().isNoContent());
		mvc.perform(con(token, get("/api/v1/auth/sesion"))).andExpect(status().isUnauthorized());
	}

	@Test
	void salirDeUnaSesionNoCierraLasOtras() throws Exception {
		String compu = entrar("carlos");
		String telefono = entrar("carlos");
		mvc.perform(con(compu, post("/api/v1/auth/logout"))).andExpect(status().isNoContent());
		mvc.perform(con(telefono, get("/api/v1/auth/sesion"))).andExpect(status().isOk());
	}

	@Test
	void sesionVencidaEs401() throws Exception {
		String token = entrar("carlos");
		jdbc.update("UPDATE sesion SET expires_at = now() - interval '1 minute'");
		mvc.perform(con(token, get("/api/v1/auth/sesion"))).andExpect(status().isUnauthorized());
	}

	@Test
	void a60MinutosSinUsoLaSesionSeCierra() throws Exception {
		String token = entrar("carlos");
		jdbc.update("UPDATE sesion SET last_activity_at = now() - interval '61 minutes'");

		mvc.perform(con(token, get("/api/v1/auth/sesion"))).andExpect(status().isUnauthorized());
		assertThat(jdbc.queryForObject("SELECT count(*) FROM sesion WHERE revoked_at IS NOT NULL", Integer.class))
				.isEqualTo(1);
	}

	@Test
	void a59MinutosSinUsoTodaviaSigue() throws Exception {
		String token = entrar("carlos");
		jdbc.update("UPDATE sesion SET last_activity_at = now() - interval '59 minutes'");
		mvc.perform(con(token, get("/api/v1/auth/sesion"))).andExpect(status().isOk());
	}

	@Test
	void lasLecturasNoRenuevanLaSesion() throws Exception {
		String token = entrar("carlos");
		jdbc.update("UPDATE sesion SET last_activity_at = now() - interval '30 minutes'");

		mvc.perform(con(token, get("/api/v1/auth/sesion"))).andExpect(status().isOk());

		assertThat(minutosSinUso()).isGreaterThanOrEqualTo(29);
	}

	@Test
	void elAvisoDeActividadRenuevaLaSesion() throws Exception {
		String token = entrar("carlos");
		jdbc.update("UPDATE sesion SET last_activity_at = now() - interval '30 minutes'");

		mvc.perform(con(token, post("/api/v1/auth/actividad"))).andExpect(status().isNoContent());

		assertThat(minutosSinUso()).isZero();
	}

	@Test
	void cualquierEscrituraRenuevaLaSesionAunqueFalle() throws Exception {
		String token = entrar("oscar");
		jdbc.update("UPDATE sesion SET last_activity_at = now() - interval '30 minutes'");

		mvc.perform(conJson(token, post("/api/v1/usuarios"), "{}")).andExpect(status().isBadRequest());

		assertThat(minutosSinUso()).isZero();
	}

	@Test
	void desactivarAlUsuarioLoSacaAunqueTengaToken() throws Exception {
		String token = entrar("carlos");
		cambiarEstado("carlos", EstadoUsuario.INACTIVO);
		mvc.perform(con(token, get("/api/v1/auth/sesion"))).andExpect(status().isUnauthorized());
	}

	@Test
	void unTokenFirmadoConOtroSecretoNoSirve() throws Exception {
		// Token HS256 válido en forma, pero firmado con otra llave.
		String falso = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIwMDAwMDAwMC0wMDAwLTAwMDAtMDAwMC0wMDAwMDAwMDAwMDEiLCJpc3MiOiJwY2NvY2EiLCJzaWQiOiIwMDAwMDAwMC0wMDAwLTAwMDAtMDAwMC0wMDAwMDAwMDAwMDEiLCJyb2wiOiJvc2NhciIsImV4cCI6NDEwMjQ0NDgwMH0.firmaFalsaQueNoCoincideConNadaDelMundoXX";
		mvc.perform(con(falso, get("/api/v1/auth/sesion"))).andExpect(status().isUnauthorized());
	}

	private long minutosSinUso() {
		return jdbc.queryForObject("SELECT floor(extract(epoch FROM now() - last_activity_at) / 60) FROM sesion",
				Long.class);
	}
}
