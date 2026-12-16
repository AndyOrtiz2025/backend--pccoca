package gt.pccoca.backend.procesos.dto;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Trámite que Paola hizo por su cuenta (desde su casa o con un cliente que la llamó).
 *
 * <ul>
 * <li>{@code tramiteId} del catálogo, o {@code nombre} libre si no está.</li>
 * <li>{@code modo} "entregado": el cliente ya pagó; {@code medio} "caja" (pagó en el local) o
 * "transferencia"; {@code dia} opcional (el cierre de caja de ese día).</li>
 * <li>{@code modo} "mostrador": queda Listo para que el mostrador lo entregue y cobre lo que falta;
 * {@code anticipo} opcional con su {@code medioAnticipo}; {@code pagaraDespues} le deja una nota al
 * mostrador para que lo cargue a Pendientes al entregarlo.</li>
 * </ul>
 */
public record TramitePaolaRequest(ClienteDto cliente, UUID tramiteId, String nombre, BigDecimal monto, String modo,
		String medio, BigDecimal anticipo, String medioAnticipo, String dia, Boolean pagaraDespues) {
}
