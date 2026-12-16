package gt.pccoca.backend.procesos.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ClienteDto(String nombre, String telefono) {
}
