package gt.pccoca.backend.reportes.dto;

import java.math.BigDecimal;

/**
 * Adelanto a un gasto del mes {@code mes}. {@code dia} (AAAA-MM-DD, por defecto hoy) y {@code deCaja}:
 * si el dinero salió de la caja ese día, el cuadre lo descuenta.
 */
public record AdelantoRequest(String mes, String dia, BigDecimal monto, Boolean deCaja) {
}
