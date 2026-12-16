package gt.pccoca.backend.pendientes.service;

import gt.pccoca.backend.inventario.entity.TipoMovimiento;
import gt.pccoca.backend.inventario.service.StockService;
import gt.pccoca.backend.pendientes.dto.CargoRequest;
import gt.pccoca.backend.pendientes.dto.CargoResponse;
import gt.pccoca.backend.pendientes.dto.CuentaRequest;
import gt.pccoca.backend.pendientes.dto.CuentaResponse;
import gt.pccoca.backend.pendientes.dto.DetalleCuenta;
import gt.pccoca.backend.pendientes.dto.PagoRequest;
import gt.pccoca.backend.pendientes.dto.PagoResponse;
import gt.pccoca.backend.pendientes.dto.ResultadoPago;
import gt.pccoca.backend.pendientes.dto.ResumenCuenta;
import gt.pccoca.backend.pendientes.dto.ResumenPendientes;
import gt.pccoca.backend.pendientes.entity.Cargo;
import gt.pccoca.backend.pendientes.entity.Cuenta;
import gt.pccoca.backend.pendientes.entity.PagoCuenta;
import gt.pccoca.backend.pendientes.repository.CargoRepository;
import gt.pccoca.backend.pendientes.repository.CuentaRepository;
import gt.pccoca.backend.pendientes.repository.PagoCuentaRepository;
import gt.pccoca.backend.productos.entity.Presentacion;
import gt.pccoca.backend.productos.entity.Producto;
import gt.pccoca.backend.productos.repository.ProductoRepository;
import gt.pccoca.backend.shared.Textos;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.idempotency.IdempotenciaService;
import gt.pccoca.backend.shared.money.Dinero;
import gt.pccoca.backend.shared.security.UsuarioActual;
import gt.pccoca.backend.shared.time.HoraGuatemala;
import gt.pccoca.backend.ventas.service.ReglasVenta;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pendientes (fiado): el empleado registra cuentas, cargos y pagos; Paola solo lee. El precio de
 * un cargo es el del día en que se lo llevó: no cambia aunque el producto suba o baje (decidido
 * por Andy). Orden de bloqueo: la cuenta y después el producto.
 */
@Service
public class PendienteService {

	static final String DATOS = "DATOS_INVALIDOS";
	private static final Pattern TELEFONO = Pattern.compile("^\\d{4}-?\\d{4}$");
	private static final BigDecimal MAX_DINERO = BigDecimal.valueOf(100_000);

	private final CuentaRepository cuentas;
	private final CargoRepository cargos;
	private final PagoCuentaRepository pagos;
	private final ProductoRepository productos;
	private final StockService stock;
	private final IdempotenciaService idempotencia;
	private final HoraGuatemala hora;

	public PendienteService(CuentaRepository cuentas, CargoRepository cargos, PagoCuentaRepository pagos,
			ProductoRepository productos, StockService stock, IdempotenciaService idempotencia, HoraGuatemala hora) {
		this.cuentas = cuentas;
		this.cargos = cargos;
		this.pagos = pagos;
		this.productos = productos;
		this.stock = stock;
		this.idempotencia = idempotencia;
		this.hora = hora;
	}

	/** Totales de una cuenta. El saldo nunca es negativo. */
	record Saldo(BigDecimal totalCargos, BigDecimal totalPagado, BigDecimal saldo) {

		static Saldo de(List<Cargo> cs, List<PagoCuenta> ps) {
			BigDecimal cargado = Dinero.redondear(cs.stream().map(Cargo::total).reduce(BigDecimal.ZERO, BigDecimal::add));
			BigDecimal pagado = Dinero.redondear(ps.stream().map(PagoCuenta::getMonto).reduce(BigDecimal.ZERO,
					BigDecimal::add));
			return new Saldo(cargado, pagado, cargado.subtract(pagado).max(Dinero.CERO));
		}
	}

	// ─── Consultas ───

	/** Primero las que deben; después por último movimiento. */
	@Transactional(readOnly = true)
	public List<ResumenCuenta> listar() {
		List<Cuenta> activas = cuentas.findByActivaTrue();
		Set<UUID> ids = activas.stream().map(Cuenta::getId).collect(Collectors.toSet());
		Map<UUID, List<Cargo>> cargosDe = cargos.findByCuentaIdIn(ids).stream()
				.collect(Collectors.groupingBy(Cargo::getCuentaId));
		Map<UUID, List<PagoCuenta>> pagosDe = pagos.findByCuentaIdIn(ids).stream()
				.collect(Collectors.groupingBy(PagoCuenta::getCuentaId));
		var hoy = hora.hoy();
		return activas.stream().map(c -> {
			List<Cargo> cs = cargosDe.getOrDefault(c.getId(), List.of());
			List<PagoCuenta> ps = pagosDe.getOrDefault(c.getId(), List.of());
			Saldo s = Saldo.de(cs, ps);
			Instant ultimo = Stream.concat(Stream.of(c.getCreada()),
					Stream.concat(cs.stream().map(Cargo::getFecha), ps.stream().map(PagoCuenta::getFecha)))
					.max(Comparator.naturalOrder()).orElse(c.getCreada());
			Instant desde = debeDesde(cs, ps, s);
			return new ResumenCuenta(CuentaResponse.de(c), (int) cs.stream().filter(x -> x.getPagoId() == null).count(),
					s.saldo(), ultimo,
					desde == null ? null
							: (int) Math.max(0, ChronoUnit.DAYS.between(HoraGuatemala.diaDe(desde), hoy)));
		}).sorted(Comparator.comparing((ResumenCuenta r) -> r.saldo().signum() <= 0)
				.thenComparing(ResumenCuenta::ultimoMovimiento, Comparator.reverseOrder()))
				.toList();
	}

	@Transactional(readOnly = true)
	public DetalleCuenta detalle(UUID id) {
		return detalleDe(cuentas.findByIdAndActivaTrue(id).orElseThrow(PendienteService::cuentaNoExiste));
	}

	/**
	 * Para Paola: por cobrar, lo fiado y lo cobrado este mes, y lo último que registraron los
	 * empleados (12).
	 */
	@Transactional(readOnly = true)
	public ResumenPendientes resumen() {
		List<Cuenta> activas = cuentas.findByActivaTrue();
		Map<UUID, String> nombre = activas.stream().collect(Collectors.toMap(Cuenta::getId, Cuenta::getNombre));
		List<Cargo> cs = cargos.findByCuentaIdIn(nombre.keySet());
		List<PagoCuenta> ps = pagos.findByCuentaIdIn(nombre.keySet());
		Map<UUID, List<Cargo>> cargosDe = cs.stream().collect(Collectors.groupingBy(Cargo::getCuentaId));
		Map<UUID, List<PagoCuenta>> pagosDe = ps.stream().collect(Collectors.groupingBy(PagoCuenta::getCuentaId));
		List<BigDecimal> saldos = activas.stream()
				.map(c -> Saldo.de(cargosDe.getOrDefault(c.getId(), List.of()), pagosDe.getOrDefault(c.getId(), List.of()))
						.saldo())
				.toList();
		var mes = HoraGuatemala.rangoDelMes(hora.mesActual());
		Function<Instant, Boolean> delMes = f -> !f.isBefore(mes.desde()) && f.isBefore(mes.hasta());

		List<ResumenPendientes.Actividad> actividad = Stream.concat(
				cs.stream().map(c -> new ResumenPendientes.Actividad(c.getId(), c.getFecha(), "cargo", c.getCuentaId(),
						nombre.get(c.getCuentaId()), c.getRegistradoPor(), c.getCantidad() + " × " + c.getDescripcion(),
						c.total())),
				ps.stream().map(p -> new ResumenPendientes.Actividad(p.getId(), p.getFecha(),
						PagoCuenta.ABONO.equals(p.getTipo()) ? "abono" : "pago", p.getCuentaId(), nombre.get(p.getCuentaId()),
						p.getRegistradoPor(), p.getNota(), p.getMonto())))
				.sorted(Comparator.comparing(ResumenPendientes.Actividad::fecha).reversed())
				.limit(12)
				.toList();
		return new ResumenPendientes(suma(saldos.stream()), (int) saldos.stream().filter(s -> s.signum() > 0).count(),
				suma(cs.stream().filter(c -> delMes.apply(c.getFecha())).map(Cargo::total)),
				suma(ps.stream().filter(p -> delMes.apply(p.getFecha())).map(PagoCuenta::getMonto)), actividad);
	}

	// ─── Cuentas ───

	@Transactional
	public CuentaResponse crear(CuentaRequest datos) {
		Datos d = revisar(datos);
		if (cuentas.existsByGrupoAndNombreNormalizadoAndActivaTrue(d.grupo(), d.normalizado())) {
			throw conflicto("Ya existe \"" + d.nombre() + "\". Búscalo en la lista.");
		}
		Cuenta c = new Cuenta(hora.ahora());
		c.datos(d.nombre(), d.normalizado(), d.grupo(), d.telefono(), d.notas());
		return CuentaResponse.de(cuentas.save(c));
	}

	@Transactional
	public CuentaResponse editar(UUID id, CuentaRequest datos) {
		Datos d = revisar(datos);
		Cuenta c = bloqueada(id);
		if (cuentas.existsByGrupoAndNombreNormalizadoAndActivaTrueAndIdNot(d.grupo(), d.normalizado(), id)) {
			throw conflicto("Ya existe \"" + d.nombre() + "\".");
		}
		c.datos(d.nombre(), d.normalizado(), d.grupo(), d.telefono(), d.notas());
		return CuentaResponse.de(c);
	}

	/** Solo con saldo Q 0.00. Se desactiva: su historial sigue contando en los reportes. */
	@Transactional
	public void eliminar(UUID id) {
		Cuenta c = bloqueada(id);
		if (saldo(c).saldo().signum() > 0) {
			throw conflicto("Solo se puede eliminar un cliente con saldo Q 0.00");
		}
		c.desactivar();
	}

	// ─── Trámites y servicios que se pagan después ───

	/** La cuenta del cliente: la que ya tiene con ese nombre (sin importar tildes) o una nueva. */
	@Transactional
	public UUID cuentaParaCliente(String nombre, String telefono) {
		String limpio = nombre == null ? "" : Textos.limpiar(nombre);
		return cuentas.findFirstByNombreNormalizadoAndActivaTrue(Textos.normalizar(limpio)).map(Cuenta::getId)
				.orElseGet(() -> crear(new CuentaRequest(limpio, Cuenta.INDIVIDUAL, telefono, null)).id());
	}

	/** Lo que quedó debiendo de un trámite o servicio entregado, como cargo de su cuenta. */
	@Transactional
	public void cargoDeProceso(UsuarioActual yo, UUID cuentaId, String descripcion, BigDecimal monto,
			UUID procesoId) {
		Cuenta cuenta = bloqueada(cuentaId);
		if (!cuenta.isActiva()) {
			throw cuentaNoExiste();
		}
		Cargo cargo = new Cargo(cuenta.getId(), hora.ahora(), null, yo.nombre());
		cargo.datos(descripcion.length() > 150 ? descripcion.substring(0, 150) : descripcion, 1,
				Dinero.redondear(monto), null, null);
		cargo.setProcesoId(procesoId);
		cargos.save(cargo);
	}

	// ─── Cargos ───

	/** De producto: precio de hoy (con mayoreo), descuenta stock y guarda su costo por lotes. */
	@Transactional
	public CargoResponse agregarCargo(UsuarioActual yo, UUID cuentaId, CargoRequest datos) {
		boolean deProducto = revisar(datos, true);
		Cuenta cuenta = bloqueada(cuentaId);
		Cargo cargo;
		if (deProducto) {
			BusinessException noExiste = conflicto("Ese producto ya no existe");
			Producto p = productos.findConBloqueo(uuid(datos.productoId(), noExiste)).filter(Producto::isActivo)
					.orElseThrow(() -> noExiste);
			int cantidad = datos.cantidad();
			BigDecimal precio = ReglasVenta.calcularPrecio(p, Presentacion.UNIDAD, cantidad).unitario();
			BigDecimal costo = sacar(p, cantidad, "Fiado · " + cuenta.getNombre(), yo);
			cargo = new Cargo(cuenta.getId(), hora.ahora(), p.getId(), yo.nombre());
			cargo.datos(p.getNombre(), cantidad, precio, llevadoPor(cuenta, datos), nota(datos.nota(), 500));
			cargo.setCostoUnitario(costo);
		} else {
			cargo = new Cargo(cuenta.getId(), hora.ahora(), null, yo.nombre());
			cargo.datos(datos.descripcion().strip(), datos.cantidad(), Dinero.redondear(datos.precioUnitario()),
					llevadoPor(cuenta, datos), nota(datos.nota(), 500));
		}
		return CargoResponse.de(cargos.save(cargo));
	}

	/**
	 * Corregir un cargo sin pagar. El precio se queda como el día en que se lo llevó; si cambia la
	 * cantidad de un producto, solo se ajusta el stock. Queda quién lo corrigió.
	 */
	@Transactional
	public CargoResponse editarCargo(UsuarioActual yo, UUID cuentaId, UUID cargoId, CargoRequest datos) {
		boolean deProducto = revisar(datos, false);
		Cuenta cuenta = bloqueada(cuentaId);
		Cargo cargo = cargos.findById(cargoId).filter(c -> c.getCuentaId().equals(cuenta.getId()))
				.orElseThrow(() -> BusinessException.notFound("Ese cargo ya no existe"));
		if (cargo.getPagoId() != null) {
			throw conflicto("Ese cargo ya se pagó: ya no se puede editar");
		}
		if (deProducto != (cargo.getProductoId() != null)) {
			throw invalido("El tipo del cargo no coincide");
		}
		int cantidad = datos.cantidad();
		String descripcion = deProducto ? cargo.getDescripcion() : datos.descripcion().strip();
		BigDecimal precio = deProducto ? cargo.getPrecioUnitario() : Dinero.redondear(datos.precioUnitario());

		// Lo que ya abonó no puede quedar "de más".
		Saldo s = saldo(cuenta);
		BigDecimal nuevoTotal = s.totalCargos().subtract(cargo.total()).add(Dinero.multiplicar(precio, cantidad));
		if (nuevoTotal.compareTo(s.totalPagado()) < 0) {
			throw conflicto("Ya pagó " + quetzales(s.totalPagado())
					+ ": el total de la cuenta no puede quedar en menos de eso");
		}

		int diferencia = cantidad - cargo.getCantidad();
		if (deProducto && diferencia != 0) {
			Producto p = productos.findConBloqueo(cargo.getProductoId())
					.orElseThrow(() -> conflicto("Ese producto ya no existe"));
			String detalle = "Fiado · " + cuenta.getNombre() + " (corrección)";
			if (diferencia > 0) {
				BigDecimal costo = sacar(p, diferencia, detalle, yo);
				cargo.setCostoUnitario(promedio(cargo.getCostoUnitario(), cargo.getCantidad(), costo, diferencia));
			} else {
				stock.meter(p, Presentacion.UNIDAD, -diferencia, TipoMovimiento.FIADO, detalle, cargo.getCostoUnitario(), yo);
			}
		}
		cargo.datos(descripcion, cantidad, precio, llevadoPor(cuenta, datos), nota(datos.nota(), 500));
		cargo.editado(yo.nombre(), hora.ahora());
		return CargoResponse.de(cargo);
	}

	// ─── Pagos ───

	/** "Dejo un abono": baja el saldo; no puede pasar de lo que debe. */
	@Transactional
	public ResultadoPago abonar(UsuarioActual yo, UUID cuentaId, PagoRequest datos, String clave) {
		BigDecimal monto = monto(datos == null ? null : datos.monto());
		String nota = nota(datos.nota(), 200);
		return idempotencia.ejecutar(yo.id(), "abono", clave, datos, ResultadoPago.class, () -> {
			Cuenta cuenta = bloqueada(cuentaId);
			BigDecimal saldo = saldo(cuenta).saldo();
			if (saldo.signum() <= 0) {
				throw conflicto("Esta cuenta no tiene saldo pendiente");
			}
			if (monto.compareTo(saldo) > 0) {
				throw conflicto("El abono no puede ser mayor a lo que debe (" + quetzales(saldo) + ")");
			}
			PagoCuenta pago = pagos.save(new PagoCuenta(cuenta.getId(), hora.ahora(), PagoCuenta.ABONO, monto, nota,
					yo.nombre(), saldo.subtract(monto)));
			return new ResultadoPago(PagoResponse.de(pago, List.of()), detalleDe(cuenta));
		});
	}

	/** "Vamos a pagar esto": paga los cargos elegidos. Con abonos previos, nunca más que el saldo. */
	@Transactional
	public ResultadoPago pagarCargos(UsuarioActual yo, UUID cuentaId, PagoRequest datos, String clave) {
		if (datos == null || datos.cargoIds() == null || datos.cargoIds().isEmpty()) {
			throw invalido("Selecciona al menos un cargo");
		}
		if (datos.cargoIds().size() > 200) {
			throw invalido("Máximo 200 cargos");
		}
		String nota = nota(datos.nota(), 200);
		return idempotencia.ejecutar(yo.id(), "pagar-cargos", clave, datos, ResultadoPago.class, () -> {
			Cuenta cuenta = bloqueada(cuentaId);
			List<Cargo> deLaCuenta = cargos.findByCuentaIdOrderByFechaDesc(cuenta.getId());
			Map<String, Cargo> porId = deLaCuenta.stream().collect(Collectors.toMap(c -> c.getId().toString(),
					Function.identity()));
			List<Cargo> elegidos = new ArrayList<>();
			Set<String> vistos = new HashSet<>();
			for (String id : datos.cargoIds()) {
				Cargo c = porId.get(id);
				if (c == null) {
					throw conflicto("Algún cargo no pertenece a esta cuenta");
				}
				if (vistos.add(id)) {
					elegidos.add(c);
				}
			}
			if (elegidos.stream().anyMatch(c -> c.getPagoId() != null)) {
				throw conflicto("Algún cargo ya estaba pagado");
			}
			BigDecimal saldo = saldo(cuenta).saldo();
			if (saldo.signum() <= 0) {
				throw conflicto("Esta cuenta no tiene saldo pendiente");
			}
			BigDecimal monto = suma(elegidos.stream().map(Cargo::total)).min(saldo);
			PagoCuenta pago = pagos.save(new PagoCuenta(cuenta.getId(), hora.ahora(), PagoCuenta.CARGOS, monto, nota,
					yo.nombre(), saldo.subtract(monto)));
			elegidos.forEach(c -> c.pagado(pago.getId()));
			return new ResultadoPago(PagoResponse.de(pago, elegidos.stream().map(Cargo::getId).toList()),
					detalleDe(cuenta));
		});
	}

	// ─── Ayudas ───

	private DetalleCuenta detalleDe(Cuenta c) {
		List<Cargo> cs = cargos.findByCuentaIdOrderByFechaDesc(c.getId());
		List<PagoCuenta> ps = pagos.findByCuentaIdOrderByFechaDesc(c.getId());
		Map<UUID, List<UUID>> cargosDePago = cs.stream().filter(x -> x.getPagoId() != null)
				.collect(Collectors.groupingBy(Cargo::getPagoId, Collectors.mapping(Cargo::getId, Collectors.toList())));
		Saldo s = Saldo.de(cs, ps);
		return new DetalleCuenta(CuentaResponse.de(c), cs.stream().map(CargoResponse::de).toList(),
				ps.stream().map(p -> PagoResponse.de(p, cargosDePago.getOrDefault(p.getId(), List.of()))).toList(),
				s.totalCargos(), s.totalPagado(), s.saldo());
	}

	private Saldo saldo(Cuenta c) {
		return Saldo.de(cargos.findByCuentaIdOrderByFechaDesc(c.getId()), pagos.findByCuentaIdOrderByFechaDesc(c.getId()));
	}

	/**
	 * Desde cuándo debe: el cargo más antiguo sin pagar. Los abonos se aplican a los cargos más
	 * antiguos primero. Sin saldo, no debe nada.
	 */
	static Instant debeDesde(List<Cargo> cs, List<PagoCuenta> ps, Saldo s) {
		if (s.saldo().signum() <= 0) {
			return null;
		}
		List<Cargo> pendientes = cs.stream().filter(c -> c.getPagoId() == null)
				.sorted(Comparator.comparing(Cargo::getFecha)).toList();
		BigDecimal abonado = suma(ps.stream().filter(p -> PagoCuenta.ABONO.equals(p.getTipo())).map(PagoCuenta::getMonto));
		for (Cargo c : pendientes) {
			if (abonado.compareTo(c.total()) >= 0) {
				abonado = abonado.subtract(c.total());
			} else {
				return c.getFecha();
			}
		}
		return pendientes.isEmpty() ? null : pendientes.getLast().getFecha();
	}

	private BigDecimal sacar(Producto p, int cantidad, String detalle, UsuarioActual yo) {
		try {
			return stock.sacar(p, Presentacion.UNIDAD, cantidad, TipoMovimiento.FIADO, detalle, yo);
		} catch (BusinessException e) {
			throw new BusinessException(e.getStatus(), e.getCode(), p.getNombre() + ": " + e.getMessage());
		}
	}

	private static BigDecimal promedio(BigDecimal costoA, int a, BigDecimal costoB, int b) {
		if (costoA == null || costoB == null) {
			return costoA == null ? costoB : costoA;
		}
		return costoA.multiply(BigDecimal.valueOf(a)).add(costoB.multiply(BigDecimal.valueOf(b)))
				.divide(BigDecimal.valueOf((long) a + b), Dinero.DECIMALES, RoundingMode.HALF_UP);
	}

	private Cuenta bloqueada(UUID id) {
		return cuentas.findConBloqueo(id).orElseThrow(PendienteService::cuentaNoExiste);
	}

	private static BusinessException cuentaNoExiste() {
		return BusinessException.notFound("Ese cliente ya no existe");
	}

	/** Solo organizaciones anotan quién se lo llevó. */
	private static String llevadoPor(Cuenta c, CargoRequest d) {
		return c.esOrganizacion() ? nota(d.llevadoPor(), 100) : null;
	}

	private static String nota(String texto, int maximo) {
		if (texto == null || texto.isBlank()) {
			return null;
		}
		String limpio = texto.strip();
		if (limpio.length() > maximo) {
			throw invalido("Máximo " + maximo + " caracteres");
		}
		return limpio;
	}

	private static BigDecimal suma(Stream<BigDecimal> montos) {
		return Dinero.redondear(montos.reduce(BigDecimal.ZERO, BigDecimal::add));
	}

	private static UUID uuid(String texto, BusinessException siNo) {
		try {
			return UUID.fromString(texto);
		} catch (IllegalArgumentException | NullPointerException e) {
			throw siNo;
		}
	}

	/** "Q 1,234.50", como formatQ del front. */
	static String quetzales(BigDecimal monto) {
		return "Q " + new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US)).format(monto);
	}

	private static BusinessException invalido(String mensaje) {
		return BusinessException.badRequest(DATOS, mensaje);
	}

	private static BusinessException conflicto(String mensaje) {
		return BusinessException.conflict("PENDIENTE_NO_VALIDO", mensaje);
	}

	// ─── La forma de lo que llegó (lo mismo que valida el front) ───

	private record Datos(String nombre, String normalizado, String grupo, String telefono, String notas) {
	}

	private static Datos revisar(CuentaRequest d) {
		if (d == null) {
			throw invalido("Escribe el nombre");
		}
		String nombre = d.nombre() == null ? "" : d.nombre().strip().replaceAll("\\s+", " ");
		if (nombre.length() < 2) {
			throw invalido("Escribe el nombre");
		}
		if (nombre.length() > 100) {
			throw invalido("Máximo 100 caracteres");
		}
		if (!Cuenta.ORGANIZACION.equals(d.grupo()) && !Cuenta.INDIVIDUAL.equals(d.grupo())) {
			throw invalido("Elige si es organización o cliente individual");
		}
		String telefono = d.telefono() == null || d.telefono().isBlank() ? null : d.telefono().strip();
		if (telefono != null && !TELEFONO.matcher(telefono).matches()) {
			throw invalido("Teléfono de 8 dígitos (ej. 5412-8890)");
		}
		return new Datos(nombre, Textos.normalizar(nombre), d.grupo(), telefono, nota(d.notas(), 500));
	}

	/** Devuelve si es de producto. */
	private static boolean revisar(CargoRequest d, boolean nuevo) {
		if (d == null || (!"producto".equals(d.tipo()) && !"libre".equals(d.tipo()))) {
			throw invalido("Elige si es un producto o algo libre");
		}
		if (d.cantidad() == null) {
			throw invalido("Escribe la cantidad");
		}
		if (d.cantidad() <= 0) {
			throw invalido("La cantidad debe ser mayor a 0");
		}
		if (d.cantidad() > 10_000) {
			throw invalido("Revisa la cantidad: máximo 10,000");
		}
		nota(d.llevadoPor(), 100);
		nota(d.nota(), 500);
		boolean deProducto = "producto".equals(d.tipo());
		if (deProducto) {
			if (nuevo && (d.productoId() == null || d.productoId().isBlank())) {
				throw invalido("Elige el producto");
			}
			return true;
		}
		String descripcion = d.descripcion() == null ? "" : d.descripcion().strip();
		if (descripcion.length() < 2) {
			throw invalido("Describe qué se llevó");
		}
		if (descripcion.length() > 150) {
			throw invalido("Máximo 150 caracteres");
		}
		if (d.precioUnitario() == null) {
			throw invalido("Escribe el precio");
		}
		if (d.precioUnitario().signum() <= 0) {
			throw invalido("El precio debe ser mayor a 0");
		}
		if (d.precioUnitario().compareTo(MAX_DINERO) > 0 || d.precioUnitario().stripTrailingZeros().scale() > 2) {
			throw invalido("Revisa el precio");
		}
		return false;
	}

	private static BigDecimal monto(BigDecimal monto) {
		if (monto == null) {
			throw invalido("Escribe el monto");
		}
		if (monto.signum() <= 0) {
			throw invalido("El monto debe ser mayor a Q 0.00");
		}
		if (monto.compareTo(MAX_DINERO) > 0 || monto.stripTrailingZeros().scale() > 2) {
			throw invalido("Revisa el monto");
		}
		return Dinero.redondear(monto);
	}
}
