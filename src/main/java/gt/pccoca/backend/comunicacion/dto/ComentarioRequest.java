package gt.pccoca.backend.comunicacion.dto;

/** Comentario del empleado: para quién ("paola" u "oscar") y el mensaje. */
public record ComentarioRequest(String para, String mensaje) {
}
