package gt.pccoca.backend.shared.security;

import gt.pccoca.backend.auth.service.SesionService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Renueva la actividad de la sesión cuando una persona hace algo: cualquier escritura (POST,
 * PATCH, PUT, DELETE), incluido el aviso de actividad del navegador. Las lecturas no renuevan.
 *
 * <p>No es un @Component a propósito: así solo corre dentro de la cadena de seguridad.
 */
public class ActividadSesionFilter extends OncePerRequestFilter {

	private static final Set<String> LECTURAS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

	private final SesionService sesiones;

	public ActividadSesionFilter(SesionService sesiones) {
		this.sesiones = sesiones;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain cadena)
			throws ServletException, IOException {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth instanceof SesionAuthentication sesion && !LECTURAS.contains(req.getMethod())) {
			sesiones.registrarActividad(sesion.getPrincipal().sesionId());
		}
		cadena.doFilter(req, res);
	}
}
