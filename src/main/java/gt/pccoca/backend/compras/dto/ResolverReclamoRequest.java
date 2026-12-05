package gt.pccoca.backend.compras.dto;

import java.math.BigDecimal;

/**
 * Resolver un reclamo al proveedor.
 *
 * @param estado repuesto, reembolsado o perdida
 * @param monto reembolso: cuánto devolvió (por defecto, lo que costó)
 */
public record ResolverReclamoRequest(String estado, BigDecimal monto, String nota) {
}
