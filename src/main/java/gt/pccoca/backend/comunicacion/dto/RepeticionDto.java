package gt.pccoca.backend.comunicacion.dto;

/** Cada cuánto se repite: "una_vez", o cada N días, semanas, meses o años. */
public record RepeticionDto(String unidad, Integer cada) {
}
