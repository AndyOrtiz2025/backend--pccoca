package gt.pccoca.backend.shared.counters;

import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Da el siguiente número de un documento sin dejar huecos.
 *
 * <p>Usa {@code UPDATE ... RETURNING} dentro de la transacción de la operación (por eso
 * {@code MANDATORY}): la fila queda bloqueada hasta que la operación termina. Si falla, se
 * revierte y el número no se gasta; dos ventas a la vez esperan su turno y nunca repiten número.
 */
@Service
public class ContadorDocumentoService {

	private static final String SIGUIENTE = """
			UPDATE contador_documento
			   SET ultimo = ultimo + 1, updated_at = now()
			 WHERE clave = ?
			RETURNING ultimo
			""";

	private final JdbcTemplate jdbc;

	public ContadorDocumentoService(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** Siguiente número (1, 2, 3…). Debe llamarse dentro de la transacción de la operación. */
	@Transactional(propagation = Propagation.MANDATORY)
	public long siguiente(TipoDocumento tipo) {
		try {
			Long numero = jdbc.queryForObject(SIGUIENTE, Long.class, tipo.clave());
			if (numero == null) {
				throw new IllegalStateException("El contador no devolvió número: " + tipo.clave());
			}
			return numero;
		} catch (EmptyResultDataAccessException ex) {
			throw new IllegalStateException("No existe el contador de documentos: " + tipo.clave(), ex);
		}
	}

	/** Siguiente número ya formateado ("000001", "D-000001", "P-0001"). */
	@Transactional(propagation = Propagation.MANDATORY)
	public String siguienteNumero(TipoDocumento tipo) {
		return tipo.formatear(siguiente(tipo));
	}
}
