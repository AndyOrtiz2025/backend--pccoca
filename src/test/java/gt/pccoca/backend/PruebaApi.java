package gt.pccoca.backend;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import gt.pccoca.backend.shared.security.LimiteIntentos;
import gt.pccoca.backend.shared.security.Rol;
import gt.pccoca.backend.usuarios.entity.EstadoUsuario;
import gt.pccoca.backend.usuarios.entity.Usuario;
import gt.pccoca.backend.usuarios.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Pruebas por HTTP con la seguridad real. Antes de cada prueba deja la base sin usuarios ni
 * sesiones y crea los de siempre (contraseña "pccoca2026").
 */
public abstract class PruebaApi extends PruebaIntegracion {

	protected static final String CONTRASENA = "pccoca2026";

	@Autowired
	private WebApplicationContext contexto;

	@Autowired
	protected JdbcTemplate jdbc;

	@Autowired
	protected UsuarioRepository usuarios;

	@Autowired
	protected PasswordEncoder encoder;

	@Autowired
	protected JsonMapper json;

	@Autowired
	protected LimiteIntentos limite;

	@Autowired
	protected CorreosEnMemoria correos;

	protected MockMvc mvc;

	@BeforeEach
	void prepararApi() {
		mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
		limpiarBase(jdbc);
		limite.reiniciar();
		correos.vaciar();
		crearUsuario("carlos", "Carlos", Rol.EMPLEADO, null);
		crearUsuario("ana", "Ana", Rol.EMPLEADO, null);
		crearUsuario("paola", "Paola", Rol.PAOLA, "paola@pccoca.com");
		crearUsuario("oscar", "Oscar", Rol.OSCAR, "oscar@pccoca.com");
	}

	/** Borra todo lo que depende de usuarios, en orden. */
	public static void limpiarBase(JdbcTemplate jdbc) {
		jdbc.update("DELETE FROM gasto_adelanto");
		jdbc.update("DELETE FROM gasto");
		jdbc.update("DELETE FROM cuadre_caja");
		jdbc.update("DELETE FROM gasto_mes");
		jdbc.update("DELETE FROM notificacion_estado");
		jdbc.update("DELETE FROM aviso_stock");
		jdbc.update("DELETE FROM recordatorio");
		jdbc.update("DELETE FROM nota_personal");
		jdbc.update("DELETE FROM comentario");
		jdbc.update("DELETE FROM historial_vaciado");
		jdbc.update("DELETE FROM archivo");
		jdbc.update("DELETE FROM nota_cliente");
		jdbc.update("DELETE FROM contrasena_cliente");
		jdbc.update("DELETE FROM dato_cliente");
		jdbc.update("DELETE FROM cliente_frecuente");
		jdbc.update("DELETE FROM cargo WHERE proceso_id IS NOT NULL");
		jdbc.update("DELETE FROM nota_proceso");
		jdbc.update("DELETE FROM proceso_accesorio");
		jdbc.update("DELETE FROM proceso");
		jdbc.update("DELETE FROM entrada_accesorio");
		jdbc.update("DELETE FROM entrada_documento");
		jdbc.update("DELETE FROM entrada");
		jdbc.update("DELETE FROM cambio_precio");
		jdbc.update("DELETE FROM opcion_servicio");
		jdbc.update("DELETE FROM servicio");
		jdbc.update("DELETE FROM tramite_requisito");
		jdbc.update("DELETE FROM tramite");
		jdbc.update("DELETE FROM modulo_tramite");
		jdbc.update("DELETE FROM cargo");
		jdbc.update("DELETE FROM pago_cuenta");
		jdbc.update("DELETE FROM cuenta");
		jdbc.update("DELETE FROM recepcion_pedido");
		jdbc.update("DELETE FROM linea_pedido");
		jdbc.update("DELETE FROM pedido");
		jdbc.update("DELETE FROM reclamo");
		jdbc.update("DELETE FROM linea_devolucion");
		jdbc.update("DELETE FROM devolucion");
		jdbc.update("DELETE FROM linea_compra");
		jdbc.update("DELETE FROM compra");
		jdbc.update("DELETE FROM linea_comprobante");
		jdbc.update("DELETE FROM comprobante");
		jdbc.update("UPDATE contador_documento SET ultimo = 0");
		jdbc.update("DELETE FROM movimiento_inventario");
		jdbc.update("DELETE FROM lote");
		jdbc.update("DELETE FROM producto");
		jdbc.update("UPDATE usuario SET foto_id = NULL");
		jdbc.update("DELETE FROM imagen");
		jdbc.update("DELETE FROM subcategoria");
		jdbc.update("DELETE FROM proveedor");
		jdbc.update("DELETE FROM idempotencia");
		jdbc.update("DELETE FROM restablecer_contrasena");
		jdbc.update("DELETE FROM sesion");
		jdbc.update("DELETE FROM usuario");
	}

	protected Usuario crearUsuario(String usuario, String nombre, Rol rol, String correo) {
		Usuario u = new Usuario(usuario, nombre, rol, encoder.encode(CONTRASENA));
		u.setCorreo(correo);
		return usuarios.save(u);
	}

	protected void cambiarEstado(String usuario, EstadoUsuario estado) {
		Usuario u = usuarios.findByUsuario(usuario).orElseThrow();
		u.setEstado(estado);
		usuarios.save(u);
	}

	protected ResultActions intentarEntrar(String perfil, String usuario, String contrasena) throws Exception {
		return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new Login(perfil, usuario, contrasena))));
	}

	/** Entra y devuelve el token. */
	protected String entrar(String usuario) throws Exception {
		String perfil = usuarios.findByUsuario(usuario).orElseThrow().getRol().valor();
		String cuerpo = intentarEntrar(perfil, usuario, CONTRASENA).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return json.readTree(cuerpo).get("token").asString();
	}

	protected static MockHttpServletRequestBuilder con(String token, MockHttpServletRequestBuilder peticion) {
		return peticion.header("Authorization", "Bearer " + token);
	}

	protected static MockHttpServletRequestBuilder conJson(String token, MockHttpServletRequestBuilder peticion,
			String cuerpo) {
		return con(token, peticion).contentType(MediaType.APPLICATION_JSON).content(cuerpo);
	}

	protected JsonNode leer(ResultActions resultado) throws Exception {
		return json.readTree(resultado.andReturn().getResponse().getContentAsString());
	}

	record Login(String perfil, String usuario, String password) {
	}
}
