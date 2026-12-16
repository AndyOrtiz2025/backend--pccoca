package gt.pccoca.backend.panel.service;

import static org.assertj.core.api.Assertions.assertThat;

import gt.pccoca.backend.panel.service.AvisosStock.Tipo;
import gt.pccoca.backend.productos.entity.Categoria;
import gt.pccoca.backend.productos.entity.Producto;
import org.junit.jupiter.api.Test;

class AvisosStockTest {

	private static Producto resistol(int cajas, int sueltas) {
		Producto p = new Producto(Categoria.LIBRERIA);
		p.setUnidadesPorPaquete(12);
		p.setVendeCaja(false);
		p.setStockPaquetes(cajas);
		p.setStockSueltas(sueltas);
		p.setAlerta(3, 10);
		return p;
	}

	@Test
	void simpleAgotado() {
		Producto p = new Producto(Categoria.TECNOLOGIA);
		p.setStockDisponible(0);
		assertThat(AvisosStock.queToca(p)).containsExactly(Tipo.AGOTADO);
		p.setStockDisponible(5);
		assertThat(AvisosStock.queToca(p)).isEmpty();
		p.setStockDisponible(0);
		p.setActivo(false);
		assertThat(AvisosStock.queToca(p)).isEmpty();
	}

	@Test
	void cajasDeBodega() {
		// Estante en rojo y hay cajas cerradas: hay que abrir.
		assertThat(AvisosStock.queToca(resistol(2, 1))).containsExactly(Tipo.ABRIR);
		// Ya no quedan cajas y el estante no está en verde: hay que pedir.
		assertThat(AvisosStock.queToca(resistol(0, 8))).containsExactly(Tipo.PEDIR);
		assertThat(AvisosStock.queToca(resistol(0, 0))).containsExactlyInAnyOrder(Tipo.AGOTADO, Tipo.PEDIR);
		// Estante en verde: nada que avisar.
		assertThat(AvisosStock.queToca(resistol(2, 30))).isEmpty();
	}
}
