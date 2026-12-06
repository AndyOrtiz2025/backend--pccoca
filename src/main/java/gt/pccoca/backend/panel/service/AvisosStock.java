package gt.pccoca.backend.panel.service;

import gt.pccoca.backend.productos.entity.NivelStock;
import gt.pccoca.backend.productos.entity.Producto;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Lleva la cuenta de desde cuándo está agotado cada producto o desde cuándo hay que abrir o pedir
 * cajas: así el aviso sale una sola vez, y si vuelve a pasar después de reabastecer, sale de nuevo.
 * Se pone al día cada minuto ({@link SincronizarAvisosStock}); consultar los avisos no cambia nada.
 */
@Component
public class AvisosStock {

	/** Qué aviso de stock está vigente. */
	public enum Tipo {
		AGOTADO("agotado"), ABRIR("abrir"), PEDIR("pedir");

		private final String valor;

		Tipo(String valor) {
			this.valor = valor;
		}

		static Tipo de(String valor) {
			for (Tipo t : values()) {
				if (t.valor.equals(valor)) {
					return t;
				}
			}
			throw new IllegalArgumentException(valor);
		}
	}

	private final JdbcTemplate jdbc;

	public AvisosStock(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** Producto cuya caja no se vende (se guarda cerrada en bodega). */
	static boolean deBodega(Producto p) {
		return p.isActivo() && p.esFraccionable() && !p.seVendeLaCaja();
	}

	static Set<Tipo> queToca(Producto p) {
		Set<Tipo> tipos = new HashSet<>();
		if (p.isActivo() && p.unidadesTotales() <= 0) {
			tipos.add(Tipo.AGOTADO);
		}
		if (deBodega(p)) {
			boolean enRojo = p.nivel() == NivelStock.CRITICO;
			if (enRojo && p.getStockPaquetes() > 0) {
				tipos.add(Tipo.ABRIR);
			}
			if (p.getStockPaquetes() == 0 && p.nivel() != NivelStock.OK) {
				tipos.add(Tipo.PEDIR);
			}
		}
		return tipos;
	}

	private Map<String, Instant> guardados() {
		Map<String, Instant> guardados = new HashMap<>();
		jdbc.query("SELECT producto_id, tipo, desde FROM aviso_stock",
				rs -> {
					guardados.put(rs.getObject("producto_id", UUID.class) + ":" + rs.getString("tipo"),
							rs.getTimestamp("desde").toInstant());
				});
		return guardados;
	}

	/** Los avisos vigentes con su fecha (solo lee). */
	public Map<Tipo, Map<UUID, Instant>> vigentes() {
		Map<Tipo, Map<UUID, Instant>> vigentes = new EnumMap<>(Tipo.class);
		for (Tipo t : Tipo.values()) {
			vigentes.put(t, new HashMap<>());
		}
		guardados().forEach((clave, desde) -> {
			String[] partes = clave.split(":");
			vigentes.get(Tipo.de(partes[1])).put(UUID.fromString(partes[0]), desde);
		});
		return vigentes;
	}

	/** Pone al día los avisos con el stock de ahora. */
	public void sincronizar(List<Producto> productos, Instant ahora) {
		Map<String, Instant> guardados = guardados();
		Set<String> siguen = new HashSet<>();
		for (Producto p : productos) {
			for (Tipo t : queToca(p)) {
				String clave = p.getId() + ":" + t.valor;
				siguen.add(clave);
				if (!guardados.containsKey(clave)) {
					jdbc.update("INSERT INTO aviso_stock (producto_id, tipo, desde) VALUES (?, ?, ?) ON CONFLICT DO NOTHING",
							p.getId(), t.valor, Timestamp.from(ahora));
				}
			}
		}
		for (String clave : guardados.keySet()) {
			if (!siguen.contains(clave)) {
				String[] partes = clave.split(":");
				jdbc.update("DELETE FROM aviso_stock WHERE producto_id = ? AND tipo = ?", UUID.fromString(partes[0]),
						Tipo.de(partes[1]).valor);
			}
		}
	}
}
