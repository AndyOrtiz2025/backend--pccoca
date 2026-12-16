package gt.pccoca.backend.reportes.dto;

import java.math.BigDecimal;

/** Gasto de un mes ("2026-11"). {@code fijo}: se repite cada mes. */
public record GastoRequest(String mes, String nombre, BigDecimal monto, Boolean fijo) {
}
