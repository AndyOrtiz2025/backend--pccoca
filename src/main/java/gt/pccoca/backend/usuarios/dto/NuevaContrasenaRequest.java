package gt.pccoca.backend.usuarios.dto;

/** Contraseña nueva sin pedir la actual (Oscar a un empleado). {@code confirmar} es opcional. */
public record NuevaContrasenaRequest(String nueva, String confirmar) {
}
