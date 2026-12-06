package gt.pccoca.backend.clientes.dto;

/** Dato libre: el valor se revisa según el nombre ("DPI", "Teléfono"…). */
public record DatoRequest(String nombre, String valor) {
}
