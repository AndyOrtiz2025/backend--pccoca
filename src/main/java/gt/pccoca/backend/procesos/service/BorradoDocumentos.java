package gt.pccoca.backend.procesos.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Cada madrugada (hora de Guatemala) borra los documentos de los clientes de las entradas que se
 * entregaron o descartaron hace más de 30 días.
 */
@Component
public class BorradoDocumentos {

	private static final Logger LOG = LoggerFactory.getLogger(BorradoDocumentos.class);

	private final ProcesoService procesos;

	public BorradoDocumentos(ProcesoService procesos) {
		this.procesos = procesos;
	}

	@Scheduled(cron = "0 15 4 * * *", zone = "America/Guatemala")
	public void borrar() {
		int n = procesos.borrarDocumentosVencidos();
		if (n > 0) {
			LOG.info("Se borraron los documentos de {} entradas (30 días después de entregar o descartar)", n);
		}
	}
}
