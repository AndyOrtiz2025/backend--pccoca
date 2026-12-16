package gt.pccoca.backend.procesos.dto;

import java.math.BigDecimal;

/** Cambios sobre un proceso: nuevo estado, cobro ({@code total} y {@code detalle}) o nota ({@code texto}). */
public record ProcesoRequest(String estado, BigDecimal total, String detalle, String texto) {
}
