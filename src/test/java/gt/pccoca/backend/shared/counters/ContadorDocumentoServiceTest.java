package gt.pccoca.backend.shared.counters;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import gt.pccoca.backend.PruebaIntegracion;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

class ContadorDocumentoServiceTest extends PruebaIntegracion {

	@Autowired
	private ContadorDocumentoService contador;

	@Autowired
	private TransactionTemplate transaccion;

	@Autowired
	private JdbcTemplate jdbc;

	@BeforeEach
	void reiniciar() {
		jdbc.update("UPDATE contador_documento SET ultimo = 0");
	}

	@Test
	void losNumerosSalenSeguidosYConSuFormato() {
		assertThat(transaccion.execute(t -> contador.siguienteNumero(TipoDocumento.COMPROBANTE))).isEqualTo("000001");
		assertThat(transaccion.execute(t -> contador.siguienteNumero(TipoDocumento.COMPROBANTE))).isEqualTo("000002");
		assertThat(transaccion.execute(t -> contador.siguienteNumero(TipoDocumento.DEVOLUCION))).isEqualTo("D-000001");
		assertThat(transaccion.execute(t -> contador.siguienteNumero(TipoDocumento.PEDIDO))).isEqualTo("P-0001");
	}

	@Test
	void siLaOperacionFallaElNumeroNoSeGasta() {
		transaccion.execute(t -> contador.siguiente(TipoDocumento.COMPROBANTE)); // 1

		assertThatThrownBy(() -> transaccion.execute(t -> {
			contador.siguiente(TipoDocumento.COMPROBANTE); // 2, pero la venta falla
			throw new IllegalStateException("Stock insuficiente");
		})).isInstanceOf(IllegalStateException.class);

		assertThat(transaccion.execute(t -> contador.siguiente(TipoDocumento.COMPROBANTE))).isEqualTo(2L);
	}

	@Test
	void fueraDeUnaTransaccionNoSePuedePedirNumero() {
		assertThatThrownBy(() -> contador.siguiente(TipoDocumento.COMPROBANTE))
				.isInstanceOf(IllegalTransactionStateException.class);
	}

	@Test
	void variasVentasAlMismoTiempoNuncaRepitenNiSaltanNumeros() throws Exception {
		int ventas = 20;
		Callable<Long> vender = () -> transaccion.execute(t -> contador.siguiente(TipoDocumento.COMPROBANTE));
		List<Future<Long>> resultados = new ArrayList<>();
		try (ExecutorService hilos = Executors.newFixedThreadPool(8)) {
			for (int i = 0; i < ventas; i++) {
				resultados.add(hilos.submit(vender));
			}
		}
		List<Long> numeros = new ArrayList<>();
		for (Future<Long> r : resultados) {
			numeros.add(r.get());
		}
		assertThat(numeros).doesNotHaveDuplicates().hasSize(ventas);
		assertThat(numeros).allMatch(n -> n >= 1 && n <= ventas);
	}

	@Test
	void formatoConMasDigitosDeLosPrevistos() {
		assertThat(TipoDocumento.PEDIDO.formatear(12345)).isEqualTo("P-12345");
	}
}
