package gt.pccoca.backend.shared.idempotency;

import gt.pccoca.backend.shared.exception.BusinessException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * No registrar dos veces lo mismo (ventas, compras, devoluciones, abonos, pagos de cargos).
 *
 * <p>Cómo funciona, dentro de la misma transacción de la operación:
 * <ol>
 * <li>Se inserta la clave con {@code ON CONFLICT DO NOTHING}. Si otra petición con la misma
 * clave todavía se está guardando (doble clic), PostgreSQL hace esperar a esta hasta que la
 * primera termine (máximo {@value #ESPERA_MAXIMA}).</li>
 * <li>Si la clave es nueva: se ejecuta la operación y se guarda su respuesta.</li>
 * <li>Si ya existía: mismos datos → se devuelve la respuesta de la primera vez, sin registrar
 * nada; otros datos → 409.</li>
 * </ol>
 * Si la operación falla, todo se revierte (también la clave) y el reintento sí registra. Las
 * claves duran 24 horas.
 */
@Service
public class IdempotenciaService {

	private static final Logger log = LoggerFactory.getLogger(IdempotenciaService.class);

	public static final Pattern FORMATO_CLAVE = Pattern.compile("^[A-Za-z0-9_-]{8,128}$");
	public static final Duration VIGENCIA = Duration.ofHours(24);
	static final String ESPERA_MAXIMA = "10s";

	public static final String CODIGO_CLAVE_INVALIDA = "IDEMPOTENCIA_CLAVE_INVALIDA";
	public static final String CODIGO_OTROS_DATOS = "IDEMPOTENCIA_OTROS_DATOS";
	public static final String CODIGO_EN_CURSO = "IDEMPOTENCIA_EN_CURSO";
	public static final String MSG_CLAVE_INVALIDA = "La clave de la operación no es válida.";
	public static final String MSG_OTROS_DATOS =
			"Esta operación ya se registró con otros datos. Revisa y vuelve a confirmar.";
	public static final String MSG_EN_CURSO = "Esta operación ya se está registrando. Espera un momento.";

	private static final String INSERTAR = """
			INSERT INTO idempotencia (usuario_id, operacion, clave, hash_datos)
			VALUES (?, ?, ?, ?)
			ON CONFLICT ON CONSTRAINT uk_idempotencia_usuario_operacion_clave DO NOTHING
			""";
	private static final String BUSCAR = """
			SELECT hash_datos, respuesta::text AS respuesta, created_at
			  FROM idempotencia
			 WHERE usuario_id = ? AND operacion = ? AND clave = ?
			""";
	private static final String GUARDAR_RESPUESTA = """
			UPDATE idempotencia SET respuesta = ?::jsonb
			 WHERE usuario_id = ? AND operacion = ? AND clave = ?
			""";
	private static final String BORRAR_VENCIDA = """
			DELETE FROM idempotencia
			 WHERE usuario_id = ? AND operacion = ? AND clave = ? AND created_at < ?
			""";

	private final JdbcTemplate jdbc;
	private final JsonMapper jsonMapper;
	/** Mismo mapper pero con los mapas ordenados: así los mismos datos siempre dan el mismo hash. */
	private final JsonMapper jsonOrdenado;
	private final Clock clock;

	public IdempotenciaService(JdbcTemplate jdbc, JsonMapper jsonMapper, Clock clock) {
		this.jdbc = jdbc;
		this.jsonMapper = jsonMapper;
		this.jsonOrdenado = jsonMapper.rebuild().enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS).build();
		this.clock = clock;
	}

	/**
	 * Ejecuta {@code accion} una sola vez por clave. Debe llamarse dentro de la transacción de la
	 * operación, para que la clave y lo registrado se guarden (o se reviertan) juntos.
	 *
	 * @param usuarioId quién hace la operación (las claves son por usuario)
	 * @param operacion nombre fijo de la operación (ej. "venta", "compra")
	 * @param clave cabecera Idempotency-Key; null = se registra normal, sin protección
	 * @param datos lo que llegó en la petición (para saber si es "lo mismo")
	 * @param tipoRespuesta clase de la respuesta, para devolverla igual la segunda vez
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public <T> T ejecutar(UUID usuarioId, String operacion, String clave, Object datos, Class<T> tipoRespuesta,
			Supplier<T> accion) {
		if (clave == null) {
			return accion.get();
		}
		if (!FORMATO_CLAVE.matcher(clave).matches()) {
			throw BusinessException.badRequest(CODIGO_CLAVE_INVALIDA, MSG_CLAVE_INVALIDA);
		}
		String hash = hash(datos);

		if (!reservar(usuarioId, operacion, clave, hash)) {
			Registro anterior = buscar(usuarioId, operacion, clave);
			Instant limite = Instant.now(clock).minus(VIGENCIA);
			if (anterior.creada().isBefore(limite)) {
				// Clave de hace más de 24 horas: se olvida y se registra como nueva.
				jdbc.update(BORRAR_VENCIDA, usuarioId, operacion, clave, Timestamp.from(limite));
				if (!reservar(usuarioId, operacion, clave, hash)) {
					throw BusinessException.conflict(CODIGO_EN_CURSO, MSG_EN_CURSO);
				}
				return ejecutarYGuardar(usuarioId, operacion, clave, accion);
			}
			if (!anterior.hash().equals(hash)) {
				throw BusinessException.conflict(CODIGO_OTROS_DATOS, MSG_OTROS_DATOS);
			}
			if (anterior.respuesta() == null) {
				throw BusinessException.conflict(CODIGO_EN_CURSO, MSG_EN_CURSO);
			}
			log.info("Operación repetida ({}), se devuelve el resultado anterior", operacion);
			return jsonMapper.readValue(anterior.respuesta(), tipoRespuesta);
		}
		return ejecutarYGuardar(usuarioId, operacion, clave, accion);
	}

	/** Borra las claves de más de 24 horas (todos los días a las 3:30 a. m. de Guatemala). */
	@Scheduled(cron = "0 30 3 * * *", zone = "America/Guatemala")
	@Transactional
	public int borrarVencidas() {
		return jdbc.update("DELETE FROM idempotencia WHERE created_at < ?",
				Timestamp.from(Instant.now(clock).minus(VIGENCIA)));
	}

	private <T> T ejecutarYGuardar(UUID usuarioId, String operacion, String clave, Supplier<T> accion) {
		T resultado = accion.get();
		jdbc.update(GUARDAR_RESPUESTA, jsonMapper.writeValueAsString(resultado), usuarioId, operacion, clave);
		return resultado;
	}

	/** Intenta guardar la clave. false = ya existía. Espera si otra petición la está guardando. */
	private boolean reservar(UUID usuarioId, String operacion, String clave, String hash) {
		try {
			jdbc.execute("SET LOCAL lock_timeout = '" + ESPERA_MAXIMA + "'");
			int filas = jdbc.update(INSERTAR, usuarioId, operacion, clave, hash);
			jdbc.execute("SET LOCAL lock_timeout TO DEFAULT");
			return filas == 1;
		} catch (PessimisticLockingFailureException ex) {
			throw BusinessException.conflict(CODIGO_EN_CURSO, MSG_EN_CURSO);
		}
	}

	private Registro buscar(UUID usuarioId, String operacion, String clave) {
		List<Registro> filas = jdbc.query(BUSCAR,
				(rs, i) -> new Registro(rs.getString("hash_datos"), rs.getString("respuesta"),
						rs.getTimestamp("created_at").toInstant()),
				usuarioId, operacion, clave);
		if (filas.isEmpty()) {
			// La otra petición se revirtió justo ahora: que el usuario vuelva a intentar.
			throw BusinessException.conflict(CODIGO_EN_CURSO, MSG_EN_CURSO);
		}
		return filas.getFirst();
	}

	String hash(Object datos) {
		try {
			byte[] json = jsonOrdenado.writeValueAsString(datos).getBytes(StandardCharsets.UTF_8);
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json));
		} catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256 no disponible", ex);
		}
	}

	private record Registro(String hash, String respuesta, Instant creada) {
	}
}
