package gt.pccoca.backend.usuarios.dto;

/** Oscar crea un empleado. Las reglas se revisan en ReglasUsuario (mismos mensajes que el front). */
public record CrearEmpleadoRequest(String nombre, String usuario, String telefono, String nueva, String confirmar) {
}
