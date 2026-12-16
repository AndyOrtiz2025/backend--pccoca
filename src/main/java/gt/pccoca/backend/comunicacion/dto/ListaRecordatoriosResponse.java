package gt.pccoca.backend.comunicacion.dto;

import java.util.List;

/** Primero los que ya tocan y luego por fecha; los terminados del último mes, el más reciente primero. */
public record ListaRecordatoriosResponse(List<RecordatorioResponse> activos, List<RecordatorioResponse> terminados) {
}
