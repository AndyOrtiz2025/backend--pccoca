package gt.pccoca.backend;

import gt.pccoca.backend.shared.mail.Correo;
import gt.pccoca.backend.shared.mail.EnviadorCorreo;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Buzón de prueba: guarda los correos en vez de mandarlos. */
public class CorreosEnMemoria implements EnviadorCorreo {

	private final List<Correo> enviados = new CopyOnWriteArrayList<>();

	@Override
	public void enviar(Correo correo) {
		enviados.add(correo);
	}

	public List<Correo> enviados() {
		return List.copyOf(enviados);
	}

	public void vaciar() {
		enviados.clear();
	}
}
