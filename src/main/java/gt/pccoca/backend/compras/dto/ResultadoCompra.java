package gt.pccoca.backend.compras.dto;

import java.util.List;

/** Lo que responde registrar la compra: la compra, los avisos de costo y cuántos reclamos quedaron. */
public record ResultadoCompra(CompraResponse compra, List<AvisoCosto> avisos, int reclamos) {
}
