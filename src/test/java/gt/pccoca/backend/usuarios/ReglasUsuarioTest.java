package gt.pccoca.backend.usuarios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import gt.pccoca.backend.shared.exception.FieldValidationException;
import gt.pccoca.backend.usuarios.service.ReglasUsuario;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Mismas reglas que src/schemas/usuario.schema.ts y sugerirUsuario del front. */
class ReglasUsuarioTest {

	@Test
	void contrasena() {
		assertThat(ReglasUsuario.problemaContrasena("pccoca2026")).isNull();
		assertThat(ReglasUsuario.problemaContrasena("año2026ñ")).isNull();
		assertThat(ReglasUsuario.problemaContrasena("")).isEqualTo("Escribe la contraseña");
		assertThat(ReglasUsuario.problemaContrasena("ab12")).isEqualTo("Mínimo 8 caracteres");
		assertThat(ReglasUsuario.problemaContrasena("a1".repeat(13))).isEqualTo("Máximo 24 caracteres");
		assertThat(ReglasUsuario.problemaContrasena("12345678")).isEqualTo("Debe llevar al menos una letra");
		assertThat(ReglasUsuario.problemaContrasena("abcdefgh")).isEqualTo("Debe llevar al menos un número");
		assertThat(ReglasUsuario.problemaContrasena(" abcd1234")).isEqualTo("No puede empezar ni terminar con espacios");
	}

	@Test
	void confirmacion() {
		ReglasUsuario.validarNueva("pccoca2026", null);
		assertThatThrownBy(() -> ReglasUsuario.validarNueva("pccoca2026", "otra"))
				.isInstanceOfSatisfying(FieldValidationException.class,
						ex -> assertThat(ex.getFields()).containsEntry("confirmar", "Las contraseñas no coinciden"));
	}

	@Test
	void telefono() {
		assertThat(ReglasUsuario.normalizarTelefono("55123344")).isEqualTo("5512-3344");
		assertThat(ReglasUsuario.normalizarTelefono("5512-3344")).isEqualTo("5512-3344");
		assertThat(ReglasUsuario.normalizarTelefono("")).isNull();
		assertThat(ReglasUsuario.normalizarTelefono(null)).isNull();
		assertThatThrownBy(() -> ReglasUsuario.normalizarTelefono("1234")).isInstanceOf(FieldValidationException.class);
	}

	@Test
	void usuario() {
		assertThat(ReglasUsuario.normalizarUsuario(" Luis.P ")).isEqualTo("luis.p");
		assertThatThrownBy(() -> ReglasUsuario.normalizarUsuario("josé")).isInstanceOf(FieldValidationException.class);
		assertThatThrownBy(() -> ReglasUsuario.normalizarUsuario("ab")).isInstanceOf(FieldValidationException.class);
	}

	@Test
	void sugerirUsuario() {
		Set<String> ocupados = Set.of("luis", "luis.p", "ana", "carlos");
		assertThat(ReglasUsuario.sugerirUsuario("Luis Pérez", ocupados::contains)).isEqualTo("luis.pe");
		assertThat(ReglasUsuario.sugerirUsuario("Luis", ocupados::contains)).isEqualTo("luis2");
		assertThat(ReglasUsuario.sugerirUsuario("Ángel Ruiz", ocupados::contains)).isEqualTo("angel");
		assertThat(ReglasUsuario.sugerirUsuario("Ana", ocupados::contains)).isEqualTo("ana2");
		assertThat(ReglasUsuario.sugerirUsuario("", ocupados::contains)).isEqualTo("empleado");
		assertThat(ReglasUsuario.sugerirUsuario("Bo Li", ocupados::contains)).isEqualTo("bo.l");
	}
}
