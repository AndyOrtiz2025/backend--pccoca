package gt.pccoca.backend.shared.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Reloj del sistema (UTC) inyectable, para poder fijar la fecha en las pruebas. */
@Configuration
@EnableScheduling
public class TiempoConfig {

	@Bean
	Clock clock() {
		return Clock.systemUTC();
	}
}
