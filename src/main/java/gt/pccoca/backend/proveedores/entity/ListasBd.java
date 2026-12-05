package gt.pccoca.backend.proveedores.entity;

import gt.pccoca.backend.productos.entity.Categoria;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Listas cortas guardadas como texto separado por comas ("2,5", "libreria,varios"). */
public final class ListasBd {

	private ListasBd() {
	}

	@Converter
	public static class Dias implements AttributeConverter<List<Integer>, String> {

		@Override
		public String convertToDatabaseColumn(List<Integer> dias) {
			return dias == null || dias.isEmpty() ? null
					: String.join(",", dias.stream().sorted().distinct().map(String::valueOf).toList());
		}

		@Override
		public List<Integer> convertToEntityAttribute(String valor) {
			if (valor == null || valor.isBlank()) {
				return List.of();
			}
			List<Integer> dias = new ArrayList<>();
			for (String parte : valor.split(",")) {
				try {
					dias.add(Integer.valueOf(parte.strip()));
				} catch (NumberFormatException ex) {
					// Un valor raro en la base no tumba la pantalla: se ignora.
				}
			}
			return List.copyOf(dias);
		}
	}

	@Converter
	public static class Categorias implements AttributeConverter<List<Categoria>, String> {

		@Override
		public String convertToDatabaseColumn(List<Categoria> categorias) {
			return categorias == null ? "" : String.join(",", categorias.stream().distinct().map(Categoria::valor).toList());
		}

		@Override
		public List<Categoria> convertToEntityAttribute(String valor) {
			return valor == null || valor.isBlank() ? List.of()
					: Arrays.stream(valor.split(",")).map(Categoria::desde).toList();
		}
	}
}
