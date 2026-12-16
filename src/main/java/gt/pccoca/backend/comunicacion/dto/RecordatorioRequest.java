package gt.pccoca.backend.comunicacion.dto;

/** Lo que se elige en el formulario. {@code fecha} "2026-12-05" y {@code hora} "08:00" en Guatemala. */
public record RecordatorioRequest(String titulo, String nota, String clienteId, String fecha, String hora,
		RepeticionDto repetir, Integer insistirHoras) {
}
