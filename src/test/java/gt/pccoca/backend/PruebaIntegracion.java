package gt.pccoca.backend;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;

/** Base de las pruebas de integración: la app completa con PostgreSQL 16 real y correo en memoria. */
@SpringBootTest(properties = {
		"pccoca.jwt.secret=secreto-de-pruebas-automaticas-con-mas-de-32-bytes",
		"pccoca.app-origin=http://localhost:3000",
		"pccoca.cifrado.clave=cHJ1ZWJhcy1hdXRvbWF0aWNhcy1wY2NvY2EtbGxhdmU=",
		"pccoca.avisos-stock.activo=false",
		"pccoca.media.ruta=${java.io.tmpdir}/pccoca-pruebas-media" })
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, PruebaIntegracion.CorreoDePrueba.class })
public abstract class PruebaIntegracion {

	@TestConfiguration(proxyBeanMethods = false)
	static class CorreoDePrueba {

		@Bean
		@Primary
		CorreosEnMemoria correosEnMemoria() {
			return new CorreosEnMemoria();
		}
	}
}
