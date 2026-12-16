package gt.pccoca.backend.pendientes.dto;

/** Nuevo cliente u organización, o editar sus datos. */
public record CuentaRequest(String nombre, String grupo, String telefono, String notas) {
}
