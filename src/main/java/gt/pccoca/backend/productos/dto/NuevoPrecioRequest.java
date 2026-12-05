package gt.pccoca.backend.productos.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;

/**
 * Cambiar el precio. {@code cuando}: "ahora" (por defecto) o "al_acabarse" (entra solo cuando se
 * vendan las unidades que quedan de compras anteriores).
 */
public record NuevoPrecioRequest(
		@NotNull(message = "Elige si es por unidad o por caja")
		@Pattern(regexp = "unidad|paquete", message = "Elige si es por unidad o por caja") String presentacion,
		@NotNull(message = "Escribe el precio")
		@DecimalMin(value = "0.01", message = "El precio debe ser mayor a 0")
		@DecimalMax(value = "100000", message = "El precio es demasiado alto")
		@Digits(integer = 6, fraction = 2, message = "Máximo 2 decimales") BigDecimal precio,
		@Pattern(regexp = "ahora|al_acabarse", message = "Elige cuándo cambia el precio") String cuando) {
}
