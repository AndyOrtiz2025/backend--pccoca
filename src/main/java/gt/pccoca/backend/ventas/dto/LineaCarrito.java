package gt.pccoca.backend.ventas.dto;

/**
 * Lo que manda el navegador por cada línea: qué y cuánto. NUNCA precios (los calcula el servidor).
 *
 * @param tipo venta, consumo_interno o merma
 * @param presentacion unidad o paquete
 * @param motivo obligatorio en merma; opcional en consumo interno
 */
public record LineaCarrito(String productoId, String tipo, String presentacion, Integer cantidad, String motivo) {
}
