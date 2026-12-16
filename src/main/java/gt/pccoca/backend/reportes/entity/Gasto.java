package gt.pccoca.backend.reportes.entity;

import gt.pccoca.backend.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/** Un gasto del mes (agua, luz, una reparación…). Los fijos se copian solos al mes siguiente. */
@Entity
@Table(name = "gasto")
public class Gasto extends BaseEntity {

	@Column(nullable = false, updatable = false, length = 6)
	private String dueno;

	@Column(nullable = false, updatable = false, length = 7)
	private String mes;

	@Column(nullable = false, length = 60)
	private String nombre;

	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal monto;

	@Column(nullable = false)
	private boolean fijo;

	@Column(nullable = false)
	private int posicion;

	protected Gasto() {
	}

	public Gasto(String dueno, String mes, int posicion, String nombre, BigDecimal monto, boolean fijo) {
		this.dueno = dueno;
		this.mes = mes;
		this.posicion = posicion;
		this.nombre = nombre;
		this.monto = monto;
		this.fijo = fijo;
	}

	public void cambiar(String nombre, BigDecimal monto, boolean fijo) {
		this.nombre = nombre;
		this.monto = monto;
		this.fijo = fijo;
	}

	public String getDueno() {
		return dueno;
	}

	public String getMes() {
		return mes;
	}

	public String getNombre() {
		return nombre;
	}

	public BigDecimal getMonto() {
		return monto;
	}

	public boolean isFijo() {
		return fijo;
	}

	public int getPosicion() {
		return posicion;
	}
}
