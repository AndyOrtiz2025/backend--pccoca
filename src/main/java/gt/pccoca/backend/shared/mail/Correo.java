package gt.pccoca.backend.shared.mail;

/** Un correo de texto simple. */
public record Correo(String para, String asunto, String texto) {
}
