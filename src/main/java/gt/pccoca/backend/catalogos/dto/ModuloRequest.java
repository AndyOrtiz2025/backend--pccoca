package gt.pccoca.backend.catalogos.dto;

/** Nuevo módulo / cambiar nombre ({@code nombre}) o moverlo de lugar ({@code mover}: izquierda o derecha). */
public record ModuloRequest(String nombre, String mover) {
}
