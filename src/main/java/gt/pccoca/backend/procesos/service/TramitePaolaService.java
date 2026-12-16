package gt.pccoca.backend.procesos.service;

import gt.pccoca.backend.catalogos.entity.Tramite;
import gt.pccoca.backend.catalogos.repository.ModuloTramiteRepository;
import gt.pccoca.backend.catalogos.repository.TramiteRepository;
import gt.pccoca.backend.procesos.dto.ClienteDto;
import gt.pccoca.backend.procesos.dto.ProcesoResponse;
import gt.pccoca.backend.procesos.dto.TramitePaolaRequest;
import gt.pccoca.backend.procesos.entity.NotaProceso;
import gt.pccoca.backend.procesos.entity.Proceso;
import gt.pccoca.backend.procesos.repository.ArchivoRepository;
import gt.pccoca.backend.procesos.repository.NotaProcesoRepository;
import gt.pccoca.backend.procesos.repository.ProcesoRepository;
import gt.pccoca.backend.shared.Textos;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Trámites que Paola hace por su cuenta, sin pasar por el mostrador. Se guardan como procesos de
 * origen "paola" para que cuenten en el cuadre de caja, el reporte mensual y el dashboard.
 */
@Service
public class TramitePaolaService {

	static final String ENTREGADO = "entregado";
	static final String MOSTRADOR = "mostrador";
	static final String CAJA = "caja";
	static final String TRANSFERENCIA = "transferencia";
	private static final String SIN_NOMBRE = "Sin nombre";
	private static final int DIAS_ATRAS = 400;

	private final ProcesoRepository procesos;
	private final TramiteRepository tramites;
	private final ModuloTramiteRepository modulos;
	private final NotaProcesoRepository notas;
	private final ArchivoRepository archivos;
	private final VistaProceso vista;
	private final HoraGuatemala hora;

	public TramitePaolaService(ProcesoRepository procesos, TramiteRepository tramites, ModuloTramiteRepository modulos,
			NotaProcesoRepository notas, ArchivoRepository archivos, VistaProceso vista, HoraGuatemala hora) {
		this.procesos = procesos;
		this.tramites = tramites;
		this.modulos = modulos;
		this.notas = notas;
		this.archivos = archivos;
		this.vista = vista;
		this.hora = hora;
	}

	@Transactional
	public ProcesoResponse crear(UsuarioActual yo, TramitePaolaRequest d) {
		if (d == null) {
			throw invalido("Escribe qué trámite fue");
		}
		ClienteDto cliente = cliente(d.cliente());
		QueTramite tramite = tramite(d.tramiteId(), d.nombre());
		BigDecimal monto = ReglasProceso.dinero(d.monto(), "Escribe cuánto costó", "El monto debe ser mayor que cero");
		if (ENTREGADO.equals(d.modo())) {
			return entregado(yo, d, cliente, tramite, monto);
		}
		if (MOSTRADOR.equals(d.modo())) {
			return paraMostrador(yo, d, cliente, tramite, monto);
		}
		throw invalido("Elige si ya lo entregaste o si lo entrega el mostrador");
	}

	/** El cliente ya pagó (en el local o por transferencia): queda entregado ese día. */
	private ProcesoResponse entregado(UsuarioActual yo, TramitePaolaRequest d, ClienteDto cliente, QueTramite t,
			BigDecimal monto) {
		String medio = medio(d.medio(), "Elige si pagó en el local o por transferencia");
		Instant fecha = fechaDe(d.dia());
		Proceso p = Proceso.dePaola(cliente.nombre(), cliente.telefono(), t.id(), t.nombre(), fecha, "cancelado",
				null, TRANSFERENCIA.equals(medio) ? monto : BigDecimal.ZERO);
		p.cobro(monto, monto, TRANSFERENCIA.equals(medio) ? "Pagó por transferencia" : "Pagó en el local");
		p.entregar(fecha, yo.nombre());
		return vista.proceso(procesos.save(p), yo);
	}

	/** Lo entrega el mostrador: queda Listo y al empleado le sale lo que falta cobrar. */
	private ProcesoResponse paraMostrador(UsuarioActual yo, TramitePaolaRequest d, ClienteDto cliente, QueTramite t,
			BigDecimal monto) {
		BigDecimal anticipo = d.anticipo() == null || d.anticipo().signum() == 0 ? null
				: ReglasProceso.dinero(d.anticipo(), "Escribe cuánto pagó", "El monto debe ser mayor que cero");
		if (anticipo != null && anticipo.compareTo(monto) > 0) {
			throw invalido("Lo que ya pagó no puede ser más que el total");
		}
		String medio = null;
		String estado = "pendiente";
		String detalle = null;
		if (anticipo != null) {
			medio = medio(d.medioAnticipo(), "Elige cómo pagó lo que ya dejó");
			estado = anticipo.compareTo(monto) == 0 ? "cancelado" : "anticipo";
			detalle = "Ya pagó Q " + anticipo.toPlainString()
					+ (TRANSFERENCIA.equals(medio) ? " por transferencia" : " en el local");
		}
		Instant ahora = hora.ahora();
		Proceso p = Proceso.dePaola(cliente.nombre(), cliente.telefono(), t.id(), t.nombre(), ahora, estado, anticipo,
				TRANSFERENCIA.equals(medio) ? anticipo : BigDecimal.ZERO);
		ProcesoService.aplicarCobro(p, monto, detalle);
		p.cambiarEstado(Proceso.LISTO, ahora);
		Proceso guardado = procesos.save(p);
		if (Boolean.TRUE.equals(d.pagaraDespues())) {
			notas.save(new NotaProceso(guardado.getId(), ahora, yo.id(), yo.usuario(), yo.nombre(), false,
					"El cliente pagará después: al entregarlo, elige \"Pagará después\""));
		}
		return vista.proceso(guardado, yo);
	}

	/** Quita uno que Paola registró como ya entregado (si se equivocó en el cierre). */
	@Transactional
	public void quitar(UsuarioActual yo, UUID id) {
		Proceso p = procesos.findConBloqueo(id).filter(Proceso::esDePaola)
				.orElseThrow(() -> BusinessException.notFound("Ese trámite ya no existe"));
		if (!p.yaEntregado() || !yo.nombre().equals(p.getEntregadoPor())) {
			throw BusinessException.conflict("NO_SE_PUEDE_QUITAR",
					"Solo se pueden quitar los que registraste como ya entregados");
		}
		if (archivos.countByProcesoId(p.getId()) > 0) {
			throw BusinessException.conflict("TIENE_ARCHIVOS", "Ese trámite tiene archivos: no se puede quitar");
		}
		notas.deleteByProcesoId(p.getId());
		procesos.delete(p);
	}

	// ─── Validaciones ───

	private static ClienteDto cliente(ClienteDto c) {
		if (c == null || c.nombre() == null || c.nombre().isBlank()) {
			String telefono = c == null ? null : c.telefono();
			return ReglasProceso.cliente(new ClienteDto(SIN_NOMBRE, telefono));
		}
		return ReglasProceso.cliente(c);
	}

	/** Qué trámite fue: el del catálogo (id y "SAT · NIT…") o el nombre que escribió (sin id). */
	private record QueTramite(UUID id, String nombre) {
	}

	private QueTramite tramite(UUID id, String libre) {
		if (id != null) {
			Tramite t = tramites.findById(id).filter(Tramite::isActivo)
					.orElseThrow(() -> BusinessException.notFound("Ese trámite ya no está en el catálogo"));
			String modulo = modulos.findById(t.getModuloId()).map(m -> m.getNombre()).orElse("Otros");
			return new QueTramite(t.getId(), modulo + " · " + t.getNombre());
		}
		String limpio = libre == null ? "" : Textos.limpiar(libre);
		if (limpio.length() < 2) {
			throw invalido("Escribe qué trámite fue");
		}
		if (limpio.length() > 140) {
			throw invalido("Máximo 140 caracteres");
		}
		return new QueTramite(null, limpio);
	}

	private static String medio(String medio, String siFalta) {
		if (CAJA.equals(medio) || TRANSFERENCIA.equals(medio)) {
			return medio;
		}
		throw invalido(siFalta);
	}

	/** Hoy (ahora mismo) o un día anterior (a mediodía); nunca futuro ni de hace más de 400 días. */
	private Instant fechaDe(String dia) {
		Instant ahora = hora.ahora();
		if (dia == null || dia.isBlank()) {
			return ahora;
		}
		LocalDate d;
		try {
			d = LocalDate.parse(dia.strip());
		} catch (DateTimeParseException e) {
			throw invalido("Fecha no válida");
		}
		LocalDate hoy = HoraGuatemala.diaDe(ahora);
		if (d.isAfter(hoy)) {
			throw BusinessException.conflict("DIA_FUTURO", "Ese día todavía no llega");
		}
		if (d.isBefore(hoy.minusDays(DIAS_ATRAS))) {
			throw invalido("Ese día es muy antiguo");
		}
		return d.equals(hoy) ? ahora : HoraGuatemala.inicioDelDia(d).plus(Duration.ofHours(12));
	}

	private static BusinessException invalido(String mensaje) {
		return BusinessException.badRequest("DATOS_INVALIDOS", mensaje);
	}
}
