package gt.pccoca.backend.pendientes.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Pago a la cuenta: "abono" (monto libre que baja el saldo) o "cargos" (pagó cargos elegidos;
 * esos cargos guardan este pago). Nunca se modifica.
 */
@Entity
@Table(name = "pago_cuenta")
public class PagoCuenta extends BaseEntity {

	public static final String ABONO = "abono";
	public static final String CARGOS = "cargos";

	@Column(name = "cuenta_id", nullable = false, updatable = false)
	private UUID cuentaId;

	@Column(nullable = false, updatable = false)
	private Instant fecha;

	@Column(nullable = false, updatable = false, length = 8)
	private String tipo;

	@Column(nullable = false, precision = 12, scale = 2, updatable = false)
	private BigDecimal monto;

	@Column(length = 200, updatable = false)
	private String nota;

	@Column(name = "registrado_por", nullable = false, updatable = false, length = 60)
	private String registradoPor;

	/** Lo que quedó debiendo (para el comprobante). */
	@Column(name = "saldo_despues", nullable = false, precision = 12, scale = 2, updatable = false)
	private BigDecimal saldoDespues;

	protected PagoCuenta() {
	}

	public PagoCuenta(UUID cuentaId, Instant fecha, String tipo, BigDecimal monto, String nota, String registradoPor,
			BigDecimal saldoDespues) {
		this.cuentaId = cuentaId;
		this.fecha = fecha;
		this.tipo = tipo;
		this.monto = monto;
		this.nota = nota;
		this.registradoPor = registradoPor;
		this.saldoDespues = saldoDespues;
	}

	public UUID getCuentaId() {
		return cuentaId;
	}

	public Instant getFecha() {
		return fecha;
	}

	public String getTipo() {
		return tipo;
	}

	public BigDecimal getMonto() {
		return monto;
	}

	public String getNota() {
		return nota;
	}

	public String getRegistradoPor() {
		return registradoPor;
	}

	public BigDecimal getSaldoDespues() {
		return saldoDespues;
	}
}
