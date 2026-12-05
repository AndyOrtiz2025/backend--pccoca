package gt.pccoca.backend.ventas.dto;

import java.util.List;

/** Confirmar el carrito: las líneas y, si hay, el vale. */
public record VentaRequest(List<LineaCarrito> lineas, ValeRequest vale) {
}
