package gt.pccoca.backend.shared.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Cada tipo de error sale con el formato ApiError que el frontend ya entiende. */
class GlobalExceptionHandlerTest {

	private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-12-05T16:00:00Z"), ZoneOffset.UTC);

	private MockMvc mvc;

	record ProductoPrueba(@NotBlank(message = "Escribe el nombre del producto") String nombre,
			@Positive(message = "El precio debe ser mayor a 0") double precio) {
	}

	@RestController
	static class ControladorPrueba {

		@PostMapping("/prueba/producto")
		ProductoPrueba crear(@Valid @RequestBody ProductoPrueba producto) {
			return producto;
		}

		@GetMapping("/prueba/stock")
		void stock() {
			throw BusinessException.conflict("STOCK_INSUFICIENTE", "Stock insuficiente de Cuaderno");
		}

		@GetMapping("/prueba/campo")
		void campo() {
			throw FieldValidationException.of("mayoreo.precio", "El precio de mayoreo debe ser menor que el normal");
		}

		@GetMapping("/prueba/no-existe")
		void noExiste() {
			throw BusinessException.notFound();
		}

		@GetMapping("/prueba/prohibido")
		void prohibido() {
			throw new AccessDeniedException("rol empleado");
		}

		@GetMapping("/prueba/duplicado")
		void duplicado() {
			throw new DataIntegrityViolationException("uk_producto_codigo",
					new SQLException("duplicate key value violates unique constraint \"uk_producto_codigo\"", "23505"));
		}

		@GetMapping("/prueba/check")
		void check() {
			throw new DataIntegrityViolationException("ck_producto_stock",
					new SQLException("new row violates check constraint \"ck_producto_stock\"", "23514"));
		}

		@GetMapping("/prueba/explota")
		void explota() {
			throw new IllegalStateException("NullPointer en gt.pccoca.backend.ventas.VentaService línea 42");
		}

		@GetMapping("/prueba/parametro")
		int parametro(@RequestParam int cantidad) {
			return cantidad;
		}
	}

	@BeforeEach
	void preparar() {
		mvc = MockMvcBuilders.standaloneSetup(new ControladorPrueba())
				.setControllerAdvice(new GlobalExceptionHandler(RELOJ))
				.build();
	}

	@Test
	void validacionDelCuerpoEs400ConLosCampos() throws Exception {
		mvc.perform(post("/prueba/producto").contentType(MediaType.APPLICATION_JSON)
				.content("{\"nombre\":\"\",\"precio\":0}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.error").value("Bad Request"))
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.message").value("La solicitud tiene datos inválidos."))
				.andExpect(jsonPath("$.path").value("/prueba/producto"))
				.andExpect(jsonPath("$.fields.nombre").value("Escribe el nombre del producto"))
				.andExpect(jsonPath("$.fields.precio").value("El precio debe ser mayor a 0"))
				.andExpect(jsonPath("$.timestamp").value("2026-12-05T16:00:00Z"));
	}

	@Test
	void cuerpoIlegibleEs400RequestError() throws Exception {
		mvc.perform(post("/prueba/producto").contentType(MediaType.APPLICATION_JSON).content("{esto no es json"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("REQUEST_ERROR"))
				.andExpect(jsonPath("$.fields").doesNotExist());
	}

	@Test
	void parametroFaltanteOMalEscritoEs400RequestError() throws Exception {
		mvc.perform(get("/prueba/parametro")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("REQUEST_ERROR"));
		mvc.perform(get("/prueba/parametro").param("cantidad", "dos")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("REQUEST_ERROR"));
	}

	@Test
	void reglaDelNegocioEs409ConSuCodigoYMensaje() throws Exception {
		mvc.perform(get("/prueba/stock"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("STOCK_INSUFICIENTE"))
				.andExpect(jsonPath("$.message").value("Stock insuficiente de Cuaderno"));
	}

	@Test
	void validacionDeNegocioDeUnCampoEs400ConElNombreDelCampo() throws Exception {
		mvc.perform(get("/prueba/campo"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.fields['mayoreo.precio']")
						.value("El precio de mayoreo debe ser menor que el normal"));
	}

	@Test
	void noExisteEs404() throws Exception {
		mvc.perform(get("/prueba/no-existe"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"))
				.andExpect(jsonPath("$.message").value("No se encontró lo que buscas."));
	}

	@Test
	void sinPermisoEs403ConElMensajeDelFront() throws Exception {
		mvc.perform(get("/prueba/prohibido"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCESS_DENIED"))
				.andExpect(jsonPath("$.message").value("No tienes permiso para hacer esto"));
	}

	@Test
	void duplicadoEnLaBaseEs409SinRevelarLaRestriccion() throws Exception {
		mvc.perform(get("/prueba/duplicado"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("DUPLICATE_RESOURCE"))
				.andExpect(content().string(Matchers.not(Matchers.containsString("uk_producto"))));
	}

	@Test
	void otraRestriccionDeLaBaseEs409Generico() throws Exception {
		mvc.perform(get("/prueba/check"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CONFLICT"))
				.andExpect(content().string(Matchers.not(Matchers.containsString("ck_producto"))));
	}

	@Test
	void errorInesperadoEs500SinDetallesInternos() throws Exception {
		mvc.perform(get("/prueba/explota"))
				.andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
				.andExpect(jsonPath("$.message").value("Ocurrió un error inesperado. Intenta de nuevo."))
				.andExpect(content().string(Matchers.not(Matchers.containsString("VentaService"))))
				.andExpect(content().string(Matchers.not(Matchers.containsString("Exception"))));
	}

	@Test
	void metodoNoPermitidoEs405() throws Exception {
		mvc.perform(post("/prueba/stock"))
				.andExpect(status().isMethodNotAllowed())
				.andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
	}

	@Test
	void loQueVaAlLogNoTraeSaltosDeLinea() {
		assertThat(GlobalExceptionHandler.limpiar("/ventas\r\nINFO falso"))
				.isEqualTo("/ventas__INFO falso");
		assertThat(GlobalExceptionHandler.limpiar(null)).isNull();
	}
}
