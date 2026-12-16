package gt.pccoca.backend.shared.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * Manda el correo por SMTP (Gmail en producción, Mailpit en desarrollo). Va aparte (asíncrono)
 * para que la respuesta tarde lo mismo exista o no el correo, y para no hacer esperar a nadie.
 * Si falla, solo queda en el log (sin el contenido: lleva el enlace para cambiar la contraseña).
 */
@Component
public class SmtpEnviadorCorreo implements EnviadorCorreo {

	private static final Logger log = LoggerFactory.getLogger(SmtpEnviadorCorreo.class);

	private final JavaMailSender mailSender;
	private final String remitente;

	public SmtpEnviadorCorreo(JavaMailSender mailSender, @Value("${pccoca.correo.remitente}") String remitente) {
		this.mailSender = mailSender;
		this.remitente = remitente;
	}

	@Async
	@Override
	public void enviar(Correo correo) {
		SimpleMailMessage mensaje = new SimpleMailMessage();
		mensaje.setFrom(remitente);
		mensaje.setTo(correo.para());
		mensaje.setSubject(correo.asunto());
		mensaje.setText(correo.texto());
		try {
			mailSender.send(mensaje);
		} catch (MailException ex) {
			log.error("No se pudo enviar el correo \"{}\": {}", correo.asunto(), ex.getClass().getSimpleName());
		}
	}
}
