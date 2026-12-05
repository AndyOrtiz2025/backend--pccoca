package gt.pccoca.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class PcCocaBackendApplication {

	public static void main(String[] args) {
		SpringApplication.run(PcCocaBackendApplication.class, args);
	}

}
