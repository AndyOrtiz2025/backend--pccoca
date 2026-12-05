package gt.pccoca.backend.shared.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.proc.SecurityContext;
import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/** Firma y lectura de los tokens con HS256 y el secreto del backend. */
@Configuration
public class JwtConfig {

	@Bean
	SecretKey llaveJwt(JwtProperties propiedades) {
		return new SecretKeySpec(propiedades.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
	}

	@Bean
	JwtEncoder jwtEncoder(SecretKey llaveJwt) {
		return new NimbusJwtEncoder(new ImmutableSecret<SecurityContext>(llaveJwt));
	}

	/** Revisa la firma, el emisor y que no esté vencido. La sesión se revisa aparte. */
	@Bean
	JwtDecoder jwtDecoder(SecretKey llaveJwt, JwtProperties propiedades) {
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(llaveJwt).macAlgorithm(MacAlgorithm.HS256).build();
		decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(propiedades.issuer()));
		return decoder;
	}
}
