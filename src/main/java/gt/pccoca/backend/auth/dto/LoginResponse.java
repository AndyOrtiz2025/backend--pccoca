package gt.pccoca.backend.auth.dto;

import java.time.Instant;

/** El token nunca llega al navegador: el BFF lo guarda en su cookie HttpOnly. */
public record LoginResponse(String token, Instant expiresAt) {
}
