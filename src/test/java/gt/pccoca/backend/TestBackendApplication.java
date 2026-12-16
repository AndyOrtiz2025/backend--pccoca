package gt.pccoca.backend;

import org.springframework.boot.SpringApplication;

/** Arranca el backend con una base de Testcontainers (sin docker-compose). */
public class TestBackendApplication {

	public static void main(String[] args) {
		SpringApplication.from(PcCocaBackendApplication::main)
				.with(TestcontainersConfiguration.class)
				.run(args);
	}

}
