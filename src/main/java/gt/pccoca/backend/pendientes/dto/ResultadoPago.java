package gt.pccoca.backend.pendientes.dto;

/** El pago registrado y cómo quedó la cuenta. */
public record ResultadoPago(PagoResponse pago, DetalleCuenta detalle) {
}
