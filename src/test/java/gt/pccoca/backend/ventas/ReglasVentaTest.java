package gt.pccoca.backend.ventas.service;

import static org.assertj.core.api.Assertions.assertThat;

import gt.pccoca.backend.productos.entity.Categoria;
import gt.pccoca.backend.productos.entity.Presentacion;
import gt.pccoca.backend.productos.entity.Producto;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReglasVentaTest {

	private static BigDecimal q(String monto) {
		return new BigDecimal(monto);
	}

	private static Producto producto(Categoria categoria) {
		Producto p = new Producto(categoria);
		p.setNombre("Producto");
		p.setPrecio(q("10.00"));
		p.setMayoreo(5, q("8.00"));
		return p;
	}

	@Test
	void tecnologiaNoTieneMayoreo() {
		assertThat(ReglasVenta.calcularPrecio(producto(Categoria.LIBRERIA), Presentacion.UNIDAD, 5).mayoreo()).isTrue();
		assertThat(ReglasVenta.calcularPrecio(producto(Categoria.LIBRERIA), Presentacion.UNIDAD, 4).unitario())
				.isEqualByComparingTo("10");
		assertThat(ReglasVenta.calcularPrecio(producto(Categoria.TECNOLOGIA), Presentacion.UNIDAD, 50).unitario())
				.isEqualByComparingTo("10");
	}

	@Test
	void elMayoreoSoloSiEsMasBarato() {
		Producto p = producto(Categoria.VARIOS);
		p.setMayoreo(5, q("12.00"));
		assertThat(ReglasVenta.calcularPrecio(p, Presentacion.UNIDAD, 10).mayoreo()).isFalse();
	}

	@Test
	void productosVariosNoAplicaAConsumoInterno() {
		Producto p = producto(Categoria.VARIOS);
		p.setAplicaConsumoInterno(true);
		assertThat(ReglasVenta.validarLinea(p, TipoLinea.CONSUMO_INTERNO, Presentacion.UNIDAD, null))
				.isEqualTo("Este producto no aplica a consumo interno");
		Producto libreria = producto(Categoria.LIBRERIA);
		libreria.setAplicaConsumoInterno(true);
		assertThat(ReglasVenta.validarLinea(libreria, TipoLinea.CONSUMO_INTERNO, Presentacion.UNIDAD, null)).isNull();
	}

	@Test
	void unaCajaQueSoloSeGuardaNoSeVende() {
		Producto p = producto(Categoria.LIBRERIA);
		p.setUnidadesPorPaquete(12);
		p.setVendeCaja(false);
		assertThat(ReglasVenta.validarLinea(p, TipoLinea.VENTA, Presentacion.PAQUETE, null))
				.isEqualTo("Este producto no se vende por paquete");
	}

	@Test
	void nombreDeLaUnidadSoloSiEsPropio() {
		Producto p = producto(Categoria.LIBRERIA);
		assertThat(ReglasVenta.nombreUnidad(p, Presentacion.UNIDAD)).isNull();
		p.setNombreUnidad("Unidad");
		assertThat(ReglasVenta.nombreUnidad(p, Presentacion.UNIDAD)).isNull();
		p.setNombreUnidad("Metro");
		assertThat(ReglasVenta.nombreUnidad(p, Presentacion.UNIDAD)).isEqualTo("Metro");
		assertThat(ReglasVenta.nombreUnidad(p, Presentacion.PAQUETE)).isNull();
	}

	@Test
	void validarValeConLosMensajesDelFront() {
		assertThat(ReglasVenta.validarVale(q("0"), q("0"), q("1"))).isEqualTo("El vale solo se aplica a productos que se cobran");
		assertThat(ReglasVenta.validarVale(q("50"), q("10"), q("0"))).isEqualTo("Escribe el monto del descuento");
		assertThat(ReglasVenta.validarVale(q("50"), q("10"), q("1.234"))).isEqualTo("El monto solo puede tener centavos (2 decimales)");
		assertThat(ReglasVenta.validarVale(q("50"), q("10"), q("50"))).isEqualTo("El descuento no puede ser igual o mayor al total");
		assertThat(ReglasVenta.validarVale(q("50"), q("40"), q("10.01"))).isEqualTo(ReglasVenta.DESCUENTO_NO_FACTIBLE);
		assertThat(ReglasVenta.validarVale(q("50"), q("40"), q("10.00"))).isNull();
	}

	@Test
	void elValeRepartidoSiempreSumaExacto() {
		List<BigDecimal> partes = ReglasVenta.repartirVale(List.of(q("10.00"), q("10.00"), q("10.00")), q("1.00"));
		assertThat(partes).containsExactly(q("0.34"), q("0.33"), q("0.33"));
		List<BigDecimal> otras = ReglasVenta.repartirVale(List.of(q("5.00"), q("20.00")), q("2.50"));
		assertThat(otras).containsExactly(q("0.50"), q("2.00"));
		assertThat(ReglasVenta.repartirVale(List.of(q("0.00")), q("1.00"))).containsExactly(q("0.00"));
	}
}
