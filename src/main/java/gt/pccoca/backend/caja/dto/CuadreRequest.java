package gt.pccoca.backend.caja.dto;

import java.math.BigDecimal;

/**
 * El cierre de Paola: con cuánto abrió caja hoy ({@code fondo}), cuánto recaudó en caja
 * ({@code contado}), lo que entró por transferencia y con cuánto abrirá caja mañana.
 */
public record CuadreRequest(BigDecimal fondo, BigDecimal contado, BigDecimal transferencias,
		BigDecimal aperturaManana, String nota) {
}
