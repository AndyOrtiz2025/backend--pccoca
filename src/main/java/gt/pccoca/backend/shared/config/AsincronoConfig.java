package gt.pccoca.backend.shared.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/** Tareas en segundo plano (ej. mandar correos sin hacer esperar la respuesta). */
@Configuration
@EnableAsync
public class AsincronoConfig {
}
