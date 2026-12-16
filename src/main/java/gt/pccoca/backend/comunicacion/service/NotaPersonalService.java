package gt.pccoca.backend.comunicacion.service;

import gt.pccoca.backend.comunicacion.dto.NotaPersonalRequest;
import gt.pccoca.backend.comunicacion.dto.NotaPersonalResponse;
import gt.pccoca.backend.comunicacion.entity.NotaPersonal;
import gt.pccoca.backend.comunicacion.repository.NotaPersonalRepository;
import gt.pccoca.backend.shared.Textos;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Block de notas de Paola y Oscar: cada quien ve solo las suyas. Borrar es definitivo. */
@Service
public class NotaPersonalService {

	private static final int MAX_NOTAS = 300;

	private final NotaPersonalRepository notas;
	private final HoraGuatemala hora;

	public NotaPersonalService(NotaPersonalRepository notas, HoraGuatemala hora) {
		this.notas = notas;
		this.hora = hora;
	}

	/** La editada más reciente primero; busca en el título y el contenido. */
	@Transactional(readOnly = true)
	public List<NotaPersonalResponse> listar(UsuarioActual yo, String consulta) {
		String q = Textos.normalizar(consulta);
		return notas.findByDuenoOrderByEditadaDesc(Reglas.dueno(yo)).stream()
				.filter(n -> q.isEmpty() || Textos.normalizar(n.getTitulo() + " " + n.getContenido()).contains(q))
				.map(NotaPersonalResponse::de).toList();
	}

	@Transactional
	public NotaPersonalResponse crear(UsuarioActual yo, NotaPersonalRequest d) {
		NotaPersonalRequest limpio = revisar(d);
		String dueno = Reglas.dueno(yo);
		if (notas.countByDueno(dueno) >= MAX_NOTAS) {
			throw Reglas.conflicto("Llegaste a 300 notas: borra las que ya no uses");
		}
		return NotaPersonalResponse.de(notas.save(new NotaPersonal(dueno, limpio.titulo(), limpio.contenido(), hora.ahora())));
	}

	@Transactional
	public void editar(UsuarioActual yo, UUID id, NotaPersonalRequest d) {
		NotaPersonalRequest limpio = revisar(d);
		buscar(yo, id).editar(limpio.titulo(), limpio.contenido(), hora.ahora());
	}

	@Transactional
	public void borrar(UsuarioActual yo, UUID id) {
		notas.delete(buscar(yo, id));
	}

	private NotaPersonal buscar(UsuarioActual yo, UUID id) {
		return notas.findByIdAndDueno(id, Reglas.dueno(yo))
				.orElseThrow(() -> BusinessException.notFound("Esa nota ya no existe"));
	}

	private static NotaPersonalRequest revisar(NotaPersonalRequest d) {
		String titulo = d == null || d.titulo() == null ? "" : d.titulo().strip();
		String contenido = d == null || d.contenido() == null ? "" : d.contenido().strip();
		if (titulo.isEmpty()) {
			throw Reglas.invalido("Escribe el título");
		}
		if (titulo.length() > 80) {
			throw Reglas.invalido("Máximo 80 caracteres");
		}
		if (contenido.isEmpty()) {
			throw Reglas.invalido("Escribe la nota");
		}
		if (contenido.length() > 2000) {
			throw Reglas.invalido("Máximo 2000 caracteres");
		}
		return new NotaPersonalRequest(titulo, contenido);
	}
}
