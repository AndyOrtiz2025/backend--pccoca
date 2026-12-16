package gt.pccoca.backend.devoluciones.entity;

import gt.pccoca.backend.ventas.entity.LineaConProducto;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Una línea de la devolución: algo que el cliente devolvió ({@code estado} lleno) o algo que se
 * llevó a cambio ({@code estado} null, con su costo real por lotes).
 */
@Entity
@Table(name = "linea_devolucion")
public class LineaDevolucion extends LineaConProducto {

	public static final String DEVUELTO = "devuelto";
	public static final String LLEVO = "llevo";

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "devolucion_id", nullable = false, updatable = false)
	private Devolucion devolucion;

	@Column(nullable = false, updatable = false, length = 8)
	private String lado;

	@Column(nullable = false, updatable = false)
	private int orden;

	@Convert(converter = EstadoDevuelto.ConvertidorBd.class)
	@Column(length = 12, updatable = false)
	private EstadoDevuelto estado;

	@Column(length = 120, updatable = false)
	private String nota;

	protected LineaDevolucion() {
	}

	/** Lo que devolvió el cliente. */
	public static LineaDevolucion devuelta(Copia copia, EstadoDevuelto estado, String nota) {
		LineaDevolucion l = new LineaDevolucion(copia, DEVUELTO);
		l.estado = estado;
		l.nota = nota;
		return l;
	}

	/** Lo que se llevó a cambio. */
	public static LineaDevolucion llevada(Copia copia) {
		return new LineaDevolucion(copia, LLEVO);
	}

	private LineaDevolucion(Copia copia, String lado) {
		super(copia);
		this.lado = lado;
	}

	void asignar(Devolucion devolucion, int orden) {
		this.devolucion = devolucion;
		this.orden = orden;
	}

	public boolean esDevuelto() {
		return DEVUELTO.equals(lado);
	}

	public Devolucion getDevolucion() {
		return devolucion;
	}

	public EstadoDevuelto getEstado() {
		return estado;
	}

	public String getNota() {
		return nota;
	}
}
