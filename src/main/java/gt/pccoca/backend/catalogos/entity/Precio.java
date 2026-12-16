package gt.pccoca.backend.catalogos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * Precio de un trámite o servicio: fijo, rango ("según vehículo") o pendiente ({@code monto}
 * null), con una nota opcional ("Q 35.00 si es solo ratificación").
 */
@Embeddable
public class Precio {

	/** "Pendiente": sin monto ni nota. */
	public static final Precio PENDIENTE = new Precio(null, null, null);

	@Column(name = "precio", precision = 12, scale = 2)
	private BigDecimal monto;

	@Column(name = "precio_max", precision = 12, scale = 2)
	private BigDecimal montoMax;

	@Column(name = "nota_precio", length = 160)
	private String nota;

	protected Precio() {
	}

	public Precio(BigDecimal monto, BigDecimal montoMax, String nota) {
		this.monto = monto;
		this.montoMax = montoMax;
		this.nota = nota;
	}

	/** ¿Es el mismo precio? La nota también cuenta. */
	public boolean igualA(Precio otro) {
		return iguales(monto, otro.monto) && iguales(montoMax, otro.montoMax)
				&& Objects.equals(nota == null ? "" : nota, otro.nota == null ? "" : otro.nota);
	}

	private static boolean iguales(BigDecimal a, BigDecimal b) {
		return a == null ? b == null : b != null && a.compareTo(b) == 0;
	}

	public BigDecimal getMonto() {
		return monto;
	}

	public BigDecimal getMontoMax() {
		return montoMax;
	}

	public String getNota() {
		return nota;
	}
}
