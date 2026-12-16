package gt.pccoca.backend.shared.security;

import java.nio.charset.StandardCharsets;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Firma de los tokens (HS256). El secreto solo lo conoce el backend: viene de JWT_SECRET y debe
 * tener al menos 32 bytes; si falta o es corto, el backend no arranca.
 */
@ConfigurationProperties(prefix = "pccoca.jwt")
public record JwtProperties(String secret, String issuer) {

	public static final int MIN_BYTES = 32;

	public JwtProperties {
		if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_BYTES) {
			throw new IllegalStateException(
					"Falta JWT_SECRET o es muy corto: debe tener al menos " + MIN_BYTES + " bytes");
		}
		if (issuer == null || issuer.isBlank()) {
			issuer = "pccoca";
		}
	}
}
