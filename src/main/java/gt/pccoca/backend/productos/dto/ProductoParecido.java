package gt.pccoca.backend.productos.dto;

import java.util.UUID;

/** Producto con un nombre igual o parecido (para avisar antes de crear un duplicado). */
public record ProductoParecido(UUID id, String codigo, String nombre, boolean activo, boolean igual) {
}
