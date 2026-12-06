package gt.pccoca.backend.panel.service;

import gt.pccoca.backend.productos.repository.ProductoRepository;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cada minuto revisa el stock y anota desde cuándo está agotado un producto o hay que abrir o pedir
 * cajas. En las pruebas automáticas se apaga ({@code pccoca.avisos-stock.activo=false}).
 */
@Component
@ConditionalOnProperty(name = "pccoca.avisos-stock.activo", havingValue = "true", matchIfMissing = true)
public class SincronizarAvisosStock {

	private final ProductoRepository productos;
	private final AvisosStock avisos;
	private final HoraGuatemala hora;

	public SincronizarAvisosStock(ProductoRepository productos, AvisosStock avisos, HoraGuatemala hora) {
		this.productos = productos;
		this.avisos = avisos;
		this.hora = hora;
	}

	@Scheduled(initialDelay = 10_000, fixedDelay = 60_000)
	@Transactional
	public void revisar() {
		avisos.sincronizar(productos.findAll(), hora.ahora());
	}
}
