package gt.pccoca.backend.shared.counters;

/** Documentos con número correlativo visible al usuario (no son IDs). */
public enum TipoDocumento {

	/** Comprobante de venta: 000001. */
	COMPROBANTE("comprobante", "", 6),
	/** Devolución: D-000001. */
	DEVOLUCION("devolucion", "D-", 6),
	/** Pedido al proveedor: P-0001. */
	PEDIDO("pedido", "P-", 4);

	private final String clave;
	private final String prefijo;
	private final int digitos;

	TipoDocumento(String clave, String prefijo, int digitos) {
		this.clave = clave;
		this.prefijo = prefijo;
		this.digitos = digitos;
	}

	/** Clave en la tabla contador_documento. */
	public String clave() {
		return clave;
	}

	/** 7 → "000007", "D-000007" o "P-0007". Si pasa de los dígitos, se muestra completo. */
	public String formatear(long numero) {
		return prefijo + String.format("%0" + digitos + "d", numero);
	}
}
