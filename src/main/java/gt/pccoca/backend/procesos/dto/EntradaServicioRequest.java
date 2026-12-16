package gt.pccoca.backend.procesos.dto;

import java.util.List;

/** "Enviar entrada de servicio técnico". El nombre y el precio salen del catálogo del servidor. */
public record EntradaServicioRequest(ClienteDto cliente, String servicioId, String opcionId, String equipo,
		String marcaModelo, String falla, List<String> accesorios, String notas) {
}
