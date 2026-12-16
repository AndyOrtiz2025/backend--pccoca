package gt.pccoca.backend.shared.security;

import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/** Petición autenticada con una sesión vigente. El principal es el {@link UsuarioActual}. */
public class SesionAuthentication extends AbstractAuthenticationToken {

	private final transient UsuarioActual usuario;

	public SesionAuthentication(UsuarioActual usuario) {
		super(List.of(new SimpleGrantedAuthority(usuario.rol().autoridad())));
		this.usuario = usuario;
		setAuthenticated(true);
	}

	@Override
	public Object getCredentials() {
		return "";
	}

	@Override
	public UsuarioActual getPrincipal() {
		return usuario;
	}

	@Override
	public String getName() {
		return usuario.usuario();
	}

	@Override
	public boolean equals(Object otro) {
		return otro instanceof SesionAuthentication s && s.usuario.equals(usuario);
	}

	@Override
	public int hashCode() {
		return usuario.hashCode();
	}
}
