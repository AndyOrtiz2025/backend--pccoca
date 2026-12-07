package gt.pccoca.backend.reportes.service;

import gt.pccoca.backend.pendientes.entity.Cargo;
import gt.pccoca.backend.pendientes.entity.PagoCuenta;
import gt.pccoca.backend.shared.money.Dinero;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Lo cobrado de Pendientes, cargo por cargo (igual que cobrosDeCargos del front). Un cargo cuenta
 * como venta cuando se paga: "Pagar seleccionados" va a sus cargos y los abonos a los más antiguos
 * primero. Si alguien abona de más, ese saldo se usa cuando se lleve algo después.
 */
final class CobrosDeCargos {

	private CobrosDeCargos() {
	}

	record Cobro(UUID cargoId, BigDecimal monto, Instant fecha, boolean completo) {
	}

	/** Un cargo o un pago en el orden en que pasaron (a la misma hora, primero el cargo). */
	private record Evento(Instant fecha, Cargo cargo, PagoCuenta pago) {
	}

	/** Lo que se va aplicando en una cuenta. */
	private static final class Cuenta {

		private final Map<UUID, BigDecimal> resta = new HashMap<>();
		private final List<Cobro> salida;

		Cuenta(List<Cargo> propios, List<Cobro> salida) {
			propios.forEach(c -> resta.put(c.getId(), c.total()));
			this.salida = salida;
		}

		BigDecimal aplicar(Cargo c, BigDecimal disponible, Instant fecha) {
			BigDecimal falta = resta.getOrDefault(c.getId(), BigDecimal.ZERO);
			BigDecimal monto = Dinero.redondear(falta.min(disponible));
			if (monto.signum() <= 0) {
				return BigDecimal.ZERO;
			}
			BigDecimal queda = Dinero.redondear(falta.subtract(monto));
			resta.put(c.getId(), queda);
			salida.add(new Cobro(c.getId(), monto, fecha, queda.signum() <= 0));
			return monto;
		}
	}

	static List<Cobro> calcular(List<Cargo> cargos, List<PagoCuenta> pagos) {
		List<Cobro> salida = new ArrayList<>();
		Map<UUID, List<PagoCuenta>> pagosDe = pagos.stream().collect(Collectors.groupingBy(PagoCuenta::getCuentaId));
		Map<UUID, List<Cargo>> cargosDe = cargos.stream().collect(Collectors.groupingBy(Cargo::getCuentaId));
		for (Map.Entry<UUID, List<Cargo>> e : cargosDe.entrySet()) {
			List<Cargo> propios = e.getValue().stream().sorted(Comparator.comparing(Cargo::getFecha)).toList();
			cuenta(propios, pagosDe.getOrDefault(e.getKey(), List.of()), salida);
		}
		return salida;
	}

	private static void cuenta(List<Cargo> propios, List<PagoCuenta> pagos, List<Cobro> salida) {
		Cuenta cuenta = new Cuenta(propios, salida);
		List<Evento> eventos = new ArrayList<>();
		propios.forEach(c -> eventos.add(new Evento(c.getFecha(), c, null)));
		pagos.forEach(p -> eventos.add(new Evento(p.getFecha(), null, p)));
		eventos.sort(Comparator.comparing(Evento::fecha).thenComparing(ev -> ev.cargo() == null));
		BigDecimal credito = BigDecimal.ZERO;
		for (Evento ev : eventos) {
			if (ev.cargo() != null) {
				if (credito.signum() > 0) {
					credito = credito.subtract(cuenta.aplicar(ev.cargo(), credito, ev.fecha()));
				}
				continue;
			}
			PagoCuenta pago = ev.pago();
			BigDecimal disponible = pago.getMonto();
			if (PagoCuenta.CARGOS.equals(pago.getTipo())) {
				for (Cargo c : propios) {
					if (pago.getId().equals(c.getPagoId())) {
						disponible = disponible.subtract(cuenta.aplicar(c, disponible, pago.getFecha()));
					}
				}
			}
			for (Cargo c : propios) {
				if (disponible.signum() <= 0 || c.getFecha().isAfter(pago.getFecha())) {
					break;
				}
				disponible = disponible.subtract(cuenta.aplicar(c, disponible, pago.getFecha()));
			}
			credito = credito.add(disponible);
		}
	}
}
