package gt.pccoca.backend.shared.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import gt.pccoca.backend.PruebaApi;
import gt.pccoca.backend.PruebaIntegracion;
import gt.pccoca.backend.shared.counters.ContadorDocumentoService;
import gt.pccoca.backend.shared.counters.TipoDocumento;
import gt.pccoca.backend.shared.exception.BusinessException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

class IdempotenciaServiceTest extends PruebaIntegracion {

	private static final UUID CARLOS = UUID.fromString("00000000-0000-0000-0000-000000000001");
	private static final UUID ANA = UUID.fromString("00000000-0000-0000-0000-000000000002");
	private static final String VENTA = "venta";

	@Autowired
	private IdempotenciaService idempotencia;

	@Autowired
	private ContadorDocumentoService contador;

	@Autowired
	private TransactionTemplate transaccion;

	@Autowired
	private JdbcTemplate jdbc;

	/** Cuántas veces se registró de verdad la operación. */
	private final AtomicInteger registradas = new AtomicInteger();

	@BeforeEach
	void reiniciar() {
		PruebaApi.limpiarBase(jdbc);
		jdbc.update("UPDATE contador_documento SET ultimo = 0");
		// Las claves son por usuario: la tabla exige que el usuario exista.
		String crear = "INSERT INTO usuario (id, usuario, nombre, rol, contrasena_hash) VALUES (?, ?, ?, 'empleado', 'x')";
		jdbc.update(crear, CARLOS, "idem.carlos", "Carlos");
		jdbc.update(crear, ANA, "idem.ana", "Ana");
		registradas.set(0);
	}

	record Venta(String producto, int cantidad) {
	}

	record Comprobante(String numero, int cantidad) {
	}

	private Comprobante vender(String clave, Venta venta) {
		return transaccion.execute(t -> idempotencia.ejecutar(CARLOS, VENTA, clave, venta, Comprobante.class, () -> {
			registradas.incrementAndGet();
			return new Comprobante(contador.siguienteNumero(TipoDocumento.COMPROBANTE), venta.cantidad());
		}));
	}

	@Test
	void mismaClaveYMismosDatosDevuelveLoMismoSinRegistrarOtraVez() {
		Comprobante primera = vender("clave-0001", new Venta("Cuaderno", 2));
		Comprobante segunda = vender("clave-0001", new Venta("Cuaderno", 2));

		assertThat(segunda).isEqualTo(primera);
		assertThat(primera.numero()).isEqualTo("000001");
		assertThat(registradas).hasValue(1);
	}

	@Test
	void mismaClaveConOtrosDatosEs409() {
		vender("clave-0002", new Venta("Cuaderno", 2));

		assertThatThrownBy(() -> vender("clave-0002", new Venta("Cuaderno", 3)))
				.isInstanceOfSatisfying(BusinessException.class, ex -> {
					assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
					assertThat(ex.getMessage())
							.isEqualTo("Esta operación ya se registró con otros datos. Revisa y vuelve a confirmar.");
				});
		assertThat(registradas).hasValue(1);
	}

	@Test
	void sinClaveSeRegistraNormal() {
		vender(null, new Venta("Cuaderno", 1));
		vender(null, new Venta("Cuaderno", 1));

		assertThat(registradas).hasValue(2);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM idempotencia", Integer.class)).isZero();
	}

	@Test
	void claveConFormatoInvalidoEs400() {
		for (String mala : new String[] { "corta", "con espacios 123", "x".repeat(129), "ñandú-1234" }) {
			assertThatThrownBy(() -> vender(mala, new Venta("Cuaderno", 1)))
					.isInstanceOfSatisfying(BusinessException.class,
							ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
		}
		assertThat(registradas).hasValue(0);
	}

	@Test
	void siLaOperacionFallaLaClaveNoQuedaYElReintentoSiRegistra() {
		assertThatThrownBy(() -> transaccion.execute(t -> idempotencia.ejecutar(CARLOS, VENTA, "clave-0003",
				new Venta("Cuaderno", 1), Comprobante.class, () -> {
					throw BusinessException.conflict("STOCK_INSUFICIENTE", "Stock insuficiente");
				}))).isInstanceOf(BusinessException.class);

		Comprobante reintento = vender("clave-0003", new Venta("Cuaderno", 1));

		assertThat(reintento.numero()).isEqualTo("000001");
		assertThat(registradas).hasValue(1);
	}

	@Test
	void lasClavesSonPorUsuarioYPorOperacion() {
		vender("clave-0004", new Venta("Cuaderno", 1));
		transaccion.execute(t -> idempotencia.ejecutar(ANA, VENTA, "clave-0004",
				new Venta("Cuaderno", 1), Comprobante.class, () -> {
					registradas.incrementAndGet();
					return new Comprobante("otro", 1);
				}));
		transaccion.execute(t -> idempotencia.ejecutar(CARLOS, "abono", "clave-0004", new Venta("Cuaderno", 1),
				Comprobante.class, () -> {
					registradas.incrementAndGet();
					return new Comprobante("otro", 1);
				}));

		assertThat(registradas).hasValue(3);
	}

	@Test
	void unaClaveDeHaceMasDe24HorasSeOlvida() {
		vender("clave-0005", new Venta("Cuaderno", 1));
		jdbc.update("UPDATE idempotencia SET created_at = now() - interval '25 hours'");

		Comprobante nueva = vender("clave-0005", new Venta("Cuaderno", 5));

		assertThat(nueva.numero()).isEqualTo("000002");
		assertThat(registradas).hasValue(2);
	}

	@Test
	void borrarVencidasSoloQuitaLasDeMasDe24Horas() {
		vender("clave-0006", new Venta("Cuaderno", 1));
		vender("clave-0007", new Venta("Cuaderno", 1));
		jdbc.update("UPDATE idempotencia SET created_at = now() - interval '25 hours' WHERE clave = 'clave-0006'");

		assertThat(idempotencia.borrarVencidas()).isEqualTo(1);
		assertThat(jdbc.queryForList("SELECT clave FROM idempotencia", String.class)).containsExactly("clave-0007");
	}

	@Test
	void losMismosDatosEnOtroOrdenDanElMismoHash() {
		Map<String, Object> a = new LinkedHashMap<>();
		a.put("producto", "Cuaderno");
		a.put("cantidad", 2);
		Map<String, Object> b = new LinkedHashMap<>();
		b.put("cantidad", 2);
		b.put("producto", "Cuaderno");

		assertThat(idempotencia.hash(a)).isEqualTo(idempotencia.hash(b)).hasSize(64);
		assertThat(idempotencia.hash(a)).isNotEqualTo(idempotencia.hash(Map.of("cantidad", 3)));
	}

	/**
	 * Doble clic: la segunda petición llega mientras la primera todavía se está guardando. La
	 * segunda espera, y devuelve el mismo comprobante sin registrar otra venta.
	 */
	@Test
	void dosClicsAlMismoTiempoConLaMismaClaveRegistranUnaSolaVenta() throws Exception {
		CountDownLatch primeraAdentro = new CountDownLatch(1);
		Venta venta = new Venta("Cuaderno", 2);

		try (ExecutorService hilos = Executors.newFixedThreadPool(2)) {
			Future<Comprobante> primera = hilos.submit(() -> transaccion.execute(t -> idempotencia.ejecutar(
					CARLOS, VENTA, "doble-clic-01", venta, Comprobante.class, () -> {
						registradas.incrementAndGet();
						primeraAdentro.countDown();
						dormir(700); // la venta tarda: la segunda llega mientras tanto
						return new Comprobante(contador.siguienteNumero(TipoDocumento.COMPROBANTE), 2);
					})));
			assertThat(primeraAdentro.await(5, TimeUnit.SECONDS)).isTrue();
			Future<Comprobante> segunda = hilos.submit(() -> vender("doble-clic-01", venta));

			assertThat(segunda.get(15, TimeUnit.SECONDS)).isEqualTo(primera.get(15, TimeUnit.SECONDS));
		}
		assertThat(registradas).hasValue(1);
		assertThat(jdbc.queryForObject("SELECT ultimo FROM contador_documento WHERE clave = 'comprobante'",
				Long.class)).isEqualTo(1L);
	}

	/** Si la primera falla mientras la segunda espera, la segunda sí registra la venta. */
	@Test
	void siElPrimerClicFallaElSegundoQueEsperabaSiRegistra() throws Exception {
		CountDownLatch primeraAdentro = new CountDownLatch(1);
		Venta venta = new Venta("Cuaderno", 1);

		try (ExecutorService hilos = Executors.newFixedThreadPool(2)) {
			Future<?> primera = hilos.submit(() -> transaccion.execute(t -> idempotencia.ejecutar(CARLOS, VENTA,
					"doble-clic-02", venta, Comprobante.class, () -> {
						primeraAdentro.countDown();
						dormir(500);
						throw BusinessException.conflict("STOCK_INSUFICIENTE", "Stock insuficiente");
					})));
			assertThat(primeraAdentro.await(5, TimeUnit.SECONDS)).isTrue();
			Future<Comprobante> segunda = hilos.submit(() -> vender("doble-clic-02", venta));

			assertThat(segunda.get(15, TimeUnit.SECONDS).numero()).isEqualTo("000001");
			assertThatThrownBy(() -> primera.get(15, TimeUnit.SECONDS)).hasCauseInstanceOf(BusinessException.class);
		}
		assertThat(registradas).hasValue(1);
	}

	private static void dormir(long ms) {
		try {
			Thread.sleep(ms);
		} catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(ex);
		}
	}
}
