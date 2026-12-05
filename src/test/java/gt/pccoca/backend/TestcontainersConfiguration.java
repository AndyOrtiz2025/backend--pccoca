package gt.pccoca.backend;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * PostgreSQL 16 real para las pruebas (el mismo que en producción), en un contenedor de Docker.
 *
 * <p>Si no hay Docker, se puede usar una base ya instalada con
 * {@code PCCOCA_TEST_BD_EXTERNA=true} y {@code SPRING_DATASOURCE_URL/USERNAME/PASSWORD}.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

	@Bean
	@ServiceConnection
	@ConditionalOnProperty(name = "pccoca.test.bd-externa", havingValue = "false", matchIfMissing = true)
	PostgreSQLContainer postgresContainer() {
		return new PostgreSQLContainer(DockerImageName.parse("postgres:16-alpine"));
	}

}
