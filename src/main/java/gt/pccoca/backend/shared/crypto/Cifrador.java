package gt.pccoca.backend.shared.crypto;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Cifra datos sensibles en la base (tarjeta SAT, datos que dictó el cliente, luego sus
 * contraseñas) con AES-256-GCM. La llave viene de DATA_ENCRYPTION_KEY (32 bytes en Base64); sin
 * ella el backend no arranca. Formato guardado: {@code v1:} + Base64(iv + cifrado + etiqueta); la
 * versión permite cambiar de llave más adelante sin perder lo anterior.
 */
@Component
public class Cifrador {

	private static final String VERSION = "v1:";
	private static final int IV_BYTES = 12;
	private static final int ETIQUETA_BITS = 128;

	private final SecretKey llave;
	private final SecureRandom azar = new SecureRandom();

	public Cifrador(@Value("${pccoca.cifrado.clave:}") String claveBase64) {
		byte[] bytes;
		try {
			bytes = Base64.getDecoder().decode(claveBase64 == null ? "" : claveBase64.strip());
		} catch (IllegalArgumentException e) {
			bytes = new byte[0];
		}
		if (bytes.length != 32) {
			throw new IllegalStateException("Falta DATA_ENCRYPTION_KEY o no es válida: deben ser 32 bytes en Base64");
		}
		this.llave = new SecretKeySpec(bytes, "AES");
	}

	/** El texto cifrado; null si no hay texto. */
	public String cifrar(String texto) {
		if (texto == null) {
			return null;
		}
		try {
			byte[] iv = new byte[IV_BYTES];
			azar.nextBytes(iv);
			Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
			cipher.init(Cipher.ENCRYPT_MODE, llave, new GCMParameterSpec(ETIQUETA_BITS, iv));
			byte[] cifrado = cipher.doFinal(texto.getBytes(StandardCharsets.UTF_8));
			ByteArrayOutputStream junto = new ByteArrayOutputStream();
			junto.writeBytes(iv);
			junto.writeBytes(cifrado);
			return VERSION + Base64.getEncoder().encodeToString(junto.toByteArray());
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException("No se pudo cifrar", e);
		}
	}

	/** El texto original; null si no hay nada guardado. */
	public String descifrar(String guardado) {
		if (guardado == null) {
			return null;
		}
		if (!guardado.startsWith(VERSION)) {
			throw new IllegalStateException("Formato de cifrado desconocido");
		}
		try {
			byte[] datos = Base64.getDecoder().decode(guardado.substring(VERSION.length()));
			if (datos.length <= IV_BYTES) {
				throw new IllegalStateException("Dato cifrado incompleto");
			}
			Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
			cipher.init(Cipher.DECRYPT_MODE, llave, new GCMParameterSpec(ETIQUETA_BITS, datos, 0, IV_BYTES));
			return new String(cipher.doFinal(datos, IV_BYTES, datos.length - IV_BYTES), StandardCharsets.UTF_8);
		} catch (GeneralSecurityException | IllegalArgumentException e) {
			throw new IllegalStateException("No se pudo descifrar", e);
		}
	}
}
