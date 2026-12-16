package gt.pccoca.backend.productos.dto;

/** {@code programado}: queda esperando a que se acaben las unidades anteriores. */
public record CambioPrecioResponse(ProductoResponse producto, boolean programado) {
}
