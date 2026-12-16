package gt.pccoca.backend.comunicacion.service;

import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.security.UsuarioActual;

/** Lo que comparten comentarios, block de notas y recordatorios. */
final class Reglas {

	private Reglas() {
	}

	static BusinessException invalido(String mensaje) {
		return BusinessException.badRequest("DATOS_INVALIDOS", mensaje);
	}

	static BusinessException conflicto(String mensaje) {
		return BusinessException.conflict("NO_VALIDO", mensaje);
	}

	/** Paola u Oscar: cada quien lo suyo. */
	static String dueno(UsuarioActual yo) {
		if (!yo.rol().esAdmin()) {
			throw BusinessException.forbidden();
		}
		return yo.rol().valor();
	}
}
