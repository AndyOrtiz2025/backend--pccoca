package gt.pccoca.backend.shared.mail;

/** Manda correos. En producción por Gmail SMTP; en las pruebas se reemplaza por uno en memoria. */
public interface EnviadorCorreo {

	void enviar(Correo correo);
}
