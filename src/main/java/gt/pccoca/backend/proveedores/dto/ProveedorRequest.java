package gt.pccoca.backend.proveedores.dto;

import java.util.List;

/** Nuevo / Editar proveedor. Las reglas se revisan en ProveedorService (mismos mensajes que el front). */
public record ProveedorRequest(String nombre, String nit, String contacto, String telefono, String correo,
		String direccion, List<Integer> diasVisita, List<String> surte, String notas) {
}
