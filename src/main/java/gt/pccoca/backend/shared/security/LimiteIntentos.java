package gt.pccoca.backend.shared.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Cuenta intentos por clave (IP, correo, usuario que no existe) en una ventana de 15 minutos.
 * Vive en memoria: alcanza para un solo servidor; al reiniciar se olvida.
 */
@Component
public class LimiteIntentos {

	public static final Duration VENTANA = Duration.ofMinutes(15);

	private record Registro(int intentos, Instant desde) {
	}

	private final Map<String, Registro> registros = new ConcurrentHashMap<>();
	private final Clock clock;

	public LimiteIntentos(Clock clock) {
		this.clock = clock;
	}

	/** ¿Ya llegó al máximo dentro de la ventana? */
	public boolean bloqueado(String clave, int maximo) {
		Registro r = vigente(clave);
		return r != null && r.intentos() >= maximo;
	}

	public void registrar(String clave) {
		Instant ahora = Instant.now(clock);
		registros.compute(clave, (k, r) -> r == null || vencido(r, ahora)
				? new Registro(1, ahora)
				: new Registro(r.intentos() + 1, r.desde()));
	}

	public void limpiar(String clave) {
		registros.remove(clave);
	}

	/** Solo para pruebas: empezar sin intentos guardados. */
	public void reiniciar() {
		registros.clear();
	}

	/** Cada 15 minutos se borran las ventanas vencidas, para no acumular memoria. */
	@Scheduled(fixedRate = 15 * 60 * 1000)
	public void borrarVencidos() {
		Instant ahora = Instant.now(clock);
		registros.values().removeIf(r -> vencido(r, ahora));
	}

	private Registro vigente(String clave) {
		Registro r = registros.get(clave);
		if (r != null && vencido(r, Instant.now(clock))) {
			registros.remove(clave, r);
			return null;
		}
		return r;
	}

	private static boolean vencido(Registro r, Instant ahora) {
		return r.desde().plus(VENTANA).isBefore(ahora);
	}
}
