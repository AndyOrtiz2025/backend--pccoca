package gt.pccoca.backend.usuarios.dto;

import jakarta.validation.constraints.NotNull;

public record ActivoRequest(@NotNull(message = "Indica si queda activo") Boolean activo) {
}
