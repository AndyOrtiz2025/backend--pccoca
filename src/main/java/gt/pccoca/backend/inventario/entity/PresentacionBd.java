package gt.pccoca.backend.inventario.entity;

import gt.pccoca.backend.productos.entity.Presentacion;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Guarda la presentación como "unidad" o "paquete". */
@Converter(autoApply = true)
public class PresentacionBd implements AttributeConverter<Presentacion, String> {

	@Override
	public String convertToDatabaseColumn(Presentacion p) {
		return p == null ? null : p.valor();
	}

	@Override
	public Presentacion convertToEntityAttribute(String valor) {
		return valor == null ? null : Presentacion.desde(valor);
	}
}
