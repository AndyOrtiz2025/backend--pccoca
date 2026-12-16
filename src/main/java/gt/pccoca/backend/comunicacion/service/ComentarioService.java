package gt.pccoca.backend.comunicacion.service;

import gt.pccoca.backend.comunicacion.dto.ComentarioEnviadoResponse;
import gt.pccoca.backend.comunicacion.dto.ComentarioRequest;
import gt.pccoca.backend.comunicacion.dto.ComentarioResponse;
import gt.pccoca.backend.comunicacion.entity.Comentario;
import gt.pccoca.backend.comunicacion.repository.ComentarioRepository;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Comentarios del empleado para Paola u Oscar. No se editan, no se contestan y nunca se borran:
 * el empleado ve si ya los vieron y si los marcaron "Entendido".
 */
@Service
public class ComentarioService {

	private static final Set<String> PARA = Set.of("paola", "oscar");
	private static final int ENVIADOS = 30;

	private final ComentarioRepository comentarios;
	private final HoraGuatemala hora;

	public ComentarioService(ComentarioRepository comentarios, HoraGuatemala hora) {
		this.comentarios = comentarios;
		this.hora = hora;
	}

	@Transactional
	public ComentarioResponse enviar(UsuarioActual yo, ComentarioRequest d) {
		if (d == null || d.para() == null || !PARA.contains(d.para())) {
			throw Reglas.invalido("Elige para quién es el comentario");
		}
		String mensaje = d.mensaje() == null ? "" : d.mensaje().strip();
		if (mensaje.length() < 3) {
			throw Reglas.invalido("Escribe el comentario");
		}
		if (mensaje.length() > 500) {
			throw Reglas.invalido("Máximo 500 caracteres");
		}
		return ComentarioResponse.de(
				comentarios.save(new Comentario(d.para(), yo.id(), yo.usuario(), yo.nombre(), mensaje, hora.ahora())));
	}

	/** "Enviados" del empleado: sus últimos 30, el más nuevo primero. */
	@Transactional(readOnly = true)
	public List<ComentarioEnviadoResponse> enviados(UsuarioActual yo) {
		return comentarios.findByDeUsuarioIdOrderByFechaDesc(yo.id(), Limit.of(ENVIADOS)).stream()
				.map(ComentarioEnviadoResponse::de).toList();
	}

	/** Bandeja de Paola u Oscar: solo lo suyo, el más nuevo primero. */
	@Transactional(readOnly = true)
	public List<ComentarioResponse> bandeja(UsuarioActual yo) {
		return comentarios.findByParaOrderByFechaDesc(Reglas.dueno(yo)).stream().map(ComentarioResponse::de).toList();
	}

	/** Al abrir la bandeja, lo nuevo queda "Visto". */
	@Transactional
	public int marcarVistos(UsuarioActual yo) {
		return comentarios.marcarVistos(Reglas.dueno(yo), hora.ahora());
	}

	/** Si es de la otra persona se responde igual que si no existiera. */
	@Transactional
	public void entendido(UsuarioActual yo, UUID id) {
		comentarios.findByIdAndPara(id, Reglas.dueno(yo))
				.orElseThrow(() -> BusinessException.notFound("Ese comentario no existe"))
				.entendido(hora.ahora());
	}
}
