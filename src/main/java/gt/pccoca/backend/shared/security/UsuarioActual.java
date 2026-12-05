package gt.pccoca.backend.shared.security;

import java.util.UUID;

/**
 * Quién hace la petición, sacado del token y confirmado contra la tabla de sesiones. En los
 * controladores se recibe con {@code @AuthenticationPrincipal UsuarioActual yo}.
 *
 * <p>El rol sale de aquí, nunca del cuerpo de la petición.
 */
public record UsuarioActual(UUID id, UUID sesionId, String usuario, String nombre, Rol rol) {
}
