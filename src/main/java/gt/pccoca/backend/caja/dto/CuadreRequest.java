package gt.pccoca.backend.caja.dto;

import java.math.BigDecimal;

/** Lo que Paola contó: el sencillo del fondo, el efectivo y lo que entró por transferencia. */
public record CuadreRequest(BigDecimal fondo, BigDecimal contado, BigDecimal transferencias, String nota) {
}
