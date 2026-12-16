package gt.pccoca.backend.productos.dto;

/**
 * Acciones sobre subcategorías: {@code crear} (nombre), {@code renombrar} (de → a; si "a" ya
 * existe se unen) y {@code eliminar} (nombre; solo sin productos).
 */
public record SubcategoriaRequest(String accion, String categoria, String nombre, String de, String a) {
}
