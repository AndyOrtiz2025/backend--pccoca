package gt.pccoca.backend.productos.dto;

/** Una subcategoría y cuántos productos (activos e inactivos) la usan. */
public record SubcategoriaResponse(String nombre, int productos) {
}
