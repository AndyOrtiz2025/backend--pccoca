package gt.pccoca.backend.shared.security;

import jakarta.servlet.http.HttpServletRequest;
import java.util.regex.Pattern;

/**
 * IP de la persona, para el límite de intentos. La manda el BFF de Next.js en X-Forwarded-For
 * (el backend no es accesible desde fuera). Se toma la última de la lista: es la que agregó el
 * último servidor de confianza; las primeras las puede escribir cualquiera. Si no viene o no
 * parece una IP, se usa la conexión.
 */
public final class IpCliente {

	private static final Pattern PATRON_IP = Pattern.compile("^[0-9a-fA-F:.]{1,45}$");

	private IpCliente() {
	}

	public static String de(HttpServletRequest req) {
		String cabecera = req.getHeader("X-Forwarded-For");
		if (cabecera != null) {
			String ultima = cabecera.substring(cabecera.lastIndexOf(',') + 1).trim();
			if (PATRON_IP.matcher(ultima).matches()) {
				return ultima;
			}
		}
		return req.getRemoteAddr();
	}
}
