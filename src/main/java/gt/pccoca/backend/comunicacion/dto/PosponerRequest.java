package gt.pccoca.backend.comunicacion.dto;

/** "Recordarme después": {@code opcion} ("1h", "3h", "manana") o una {@code fecha} y {@code hora}. */
public record PosponerRequest(String opcion, String fecha, String hora) {
}
