package gt.pccoca.backend.usuarios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import gt.pccoca.backend.PruebaApi;
import gt.pccoca.backend.usuarios.entity.EstadoUsuario;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EmpleadoControllerTest extends PruebaApi {

	private String oscar;

	@BeforeEach
	void entrarComoOscar() throws Exception {
		oscar = entrar("oscar");
	}

	private static String nuevoEmpleado(String nombre, String usuario) {
		return """
				{"nombre":"%s","usuario":"%s","telefono":"55123344","nueva":"luis2026","confirmar":"luis2026"}
				""".formatted(nombre, usuario);
	}

	@Test
	void soloOscarAdministraEmpleados() throws Exception {
		String paola = entrar("paola");
		String carlos = entrar("carlos");
		for (String token : new String[] { paola, carlos }) {
			mvc.perform(con(token, get("/api/v1/usuarios"))).andExpect(status().isForbidden())
					.andExpect(jsonPath("$.code").value("ACCESS_DENIED"))
					.andExpect(jsonPath("$.message").value("No tienes permiso para hacer esto"));
			mvc.perform(conJson(token, post("/api/v1/usuarios"), nuevoEmpleado("Luis", "luis")))
					.andExpect(status().isForbidden());
		}
		assertThat(usuarios.existsByUsuario("luis")).isFalse();
	}

	@Test
	void listaSoloEmpleadosOrdenadosPorNombreYSinEliminados() throws Exception {
		crearUsuario("beto", "Álvaro", gt.pccoca.backend.shared.security.Rol.EMPLEADO, null);
		crearUsuario("viejo", "Zoila", gt.pccoca.backend.shared.security.Rol.EMPLEADO, null);
		cambiarEstado("viejo", EstadoUsuario.ELIMINADO);

		mvc.perform(con(oscar, get("/api/v1/usuarios")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].usuario", contains("beto", "ana", "carlos")))
				.andExpect(jsonPath("$[0].rol").value("empleado"))
				.andExpect(jsonPath("$[0].activo").value(true))
				.andExpect(jsonPath("$[0].creado").isString())
				.andExpect(jsonPath("$[0].contrasenaHash").doesNotExist())
				.andExpect(jsonPath("$[0].correo").doesNotExist());
	}

	@Test
	void creaUnEmpleadoQueYaPuedeEntrar() throws Exception {
		mvc.perform(conJson(oscar, post("/api/v1/usuarios"), nuevoEmpleado("Luis Pérez", "Luis.P")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.usuario").value("luis.p"))
				.andExpect(jsonPath("$.nombre").value("Luis Pérez"))
				.andExpect(jsonPath("$.telefono").value("5512-3344"))
				.andExpect(jsonPath("$.rol").value("empleado"));

		intentarEntrar("empleado", "luis.p", "luis2026").andExpect(status().isOk());
	}

	@Test
	void noSeRepiteNiSeReusaElUsuario() throws Exception {
		mvc.perform(conJson(oscar, post("/api/v1/usuarios"), nuevoEmpleado("Otro Carlos", "carlos")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("El usuario carlos ya existe"));

		cambiarEstado("ana", EstadoUsuario.ELIMINADO);
		mvc.perform(conJson(oscar, post("/api/v1/usuarios"), nuevoEmpleado("Ana Nueva", "ana")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("El usuario ana fue de un empleado eliminado: elige otro"));
	}

	@Test
	void validaLosDatosConLosMensajesDelFront() throws Exception {
		mvc.perform(conJson(oscar, post("/api/v1/usuarios"), """
				{"nombre":"Luis","usuario":"lu","nueva":"luis2026","confirmar":"luis2026"}
				""")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fields.usuario").value("De 3 a 20: solo letras sin tilde, números y punto"));
		mvc.perform(conJson(oscar, post("/api/v1/usuarios"), """
				{"nombre":"Luis","usuario":"luis","nueva":"luis2026","confirmar":"otra2026"}
				""")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fields.confirmar").value("Las contraseñas no coinciden"));
		mvc.perform(conJson(oscar, post("/api/v1/usuarios"), """
				{"nombre":"Luis","usuario":"luis","telefono":"123","nueva":"luis2026"}
				""")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fields.telefono").value("El teléfono lleva 8 números"));
	}

	@Test
	void sugiereUnUsuarioLibre() throws Exception {
		mvc.perform(con(oscar, get("/api/v1/usuarios/sugerir").param("nombre", "Carlos Pérez")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.usuario").value("carlos.p"));
		mvc.perform(con(oscar, get("/api/v1/usuarios/sugerir").param("nombre", "María José")))
				.andExpect(jsonPath("$.usuario").value("maria"));
	}

	@Test
	void editaNombreYTelefono() throws Exception {
		mvc.perform(conJson(oscar, patch("/api/v1/usuarios/carlos"), """
				{"nombre":"Carlos López","telefono":""}
				""")).andExpect(status().isNoContent());

		var carlos = usuarios.findByUsuario("carlos").orElseThrow();
		assertThat(carlos.getNombre()).isEqualTo("Carlos López");
		assertThat(carlos.getTelefono()).isNull();
	}

	@Test
	void unEmpleadoQueNoExisteEs404() throws Exception {
		mvc.perform(conJson(oscar, patch("/api/v1/usuarios/nadie"), "{\"nombre\":\"Nadie\"}"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Ese empleado no existe"));
		// Paola no es empleada: Oscar no la puede tocar.
		mvc.perform(conJson(oscar, post("/api/v1/usuarios/paola/activo"), "{\"activo\":false}"))
				.andExpect(status().isNotFound());
	}

	@Test
	void desactivarLoSacaYNoLoDejaEntrarHastaReactivarlo() throws Exception {
		String carlos = entrar("carlos");

		mvc.perform(conJson(oscar, post("/api/v1/usuarios/carlos/activo"), "{\"activo\":false}"))
				.andExpect(status().isNoContent());
		mvc.perform(con(carlos, get("/api/v1/auth/sesion"))).andExpect(status().isUnauthorized());
		intentarEntrar("empleado", "carlos", CONTRASENA).andExpect(status().isUnauthorized());

		mvc.perform(conJson(oscar, post("/api/v1/usuarios/carlos/activo"), "{\"activo\":true}"))
				.andExpect(status().isNoContent());
		intentarEntrar("empleado", "carlos", CONTRASENA).andExpect(status().isOk());
	}

	@Test
	void asignarContrasenaCierraSusSesionesYLaNuevaSirve() throws Exception {
		String carlos = entrar("carlos");

		mvc.perform(conJson(oscar, post("/api/v1/usuarios/carlos/contrasena"), "{\"nueva\":\"carlos2027\"}"))
				.andExpect(status().isNoContent());

		mvc.perform(con(carlos, get("/api/v1/auth/sesion"))).andExpect(status().isUnauthorized());
		intentarEntrar("empleado", "carlos", "carlos2027").andExpect(status().isOk());
	}

	@Test
	void eliminarLoSacaYLoQuitaDeLaListaPeroGuardaElRegistro() throws Exception {
		String carlos = entrar("carlos");

		mvc.perform(con(oscar, delete("/api/v1/usuarios/carlos"))).andExpect(status().isNoContent());

		mvc.perform(con(carlos, get("/api/v1/auth/sesion"))).andExpect(status().isUnauthorized());
		mvc.perform(con(oscar, get("/api/v1/usuarios"))).andExpect(jsonPath("$[*].usuario", contains("ana")));
		assertThat(usuarios.findByUsuario("carlos").orElseThrow().getEstado()).isEqualTo(EstadoUsuario.ELIMINADO);
		mvc.perform(con(oscar, delete("/api/v1/usuarios/carlos"))).andExpect(status().isNotFound());
	}
}
