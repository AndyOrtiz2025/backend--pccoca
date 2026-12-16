package gt.pccoca.backend.proveedores.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gt.pccoca.backend.productos.entity.Categoria;
import gt.pccoca.backend.proveedores.entity.Proveedor;
import java.util.List;
import java.util.UUID;

/** Igual a {@code Proveedor} del front. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProveedorResponse(UUID id, String nombre, String nit, String contacto, String telefono, String correo,
		String direccion, List<Integer> diasVisita, List<Categoria> surte, String notas, boolean activo) {

	public static ProveedorResponse de(Proveedor p) {
		return new ProveedorResponse(p.getId(), p.getNombre(), p.getNit(), p.getContacto(), p.getTelefono(),
				p.getCorreo(), p.getDireccion(), p.getDiasVisita().isEmpty() ? null : p.getDiasVisita(), p.getSurte(),
				p.getNotas(), p.isActivo());
	}
}
