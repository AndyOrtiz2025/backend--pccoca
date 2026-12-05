package gt.pccoca.backend.productos.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Merma desde el producto: motivo obligatorio. */
public record MermaRequest(
		@NotNull(message = "Elige si es por unidad o por caja")
		@Pattern(regexp = "unidad|paquete", message = "Elige si es por unidad o por caja") String presentacion,
		@NotNull(message = "La cantidad debe ser mayor a 0") @Min(value = 1, message = "La cantidad debe ser mayor a 0")
		@Max(value = 100000, message = "Revisa la cantidad") Integer cantidad,
		@NotBlank(message = "Escribe el motivo (ej. dañado, vencido, humedad)")
		@Size(min = 3, max = 200, message = "Escribe el motivo (ej. dañado, vencido, humedad)") String motivo) {
}
