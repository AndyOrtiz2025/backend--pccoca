package gt.pccoca.backend.shared.exception;

/** Códigos estables de error y sus mensajes genéricos (en español, se muestran al usuario). */
public final class CodigosError {

	public static final String VALIDATION_ERROR = "VALIDATION_ERROR";
	public static final String REQUEST_ERROR = "REQUEST_ERROR";
	public static final String UNAUTHORIZED = "UNAUTHORIZED";
	public static final String ACCESS_DENIED = "ACCESS_DENIED";
	public static final String NOT_FOUND = "NOT_FOUND";
	public static final String CONFLICT = "CONFLICT";
	public static final String DUPLICATE_RESOURCE = "DUPLICATE_RESOURCE";
	public static final String METHOD_NOT_ALLOWED = "METHOD_NOT_ALLOWED";
	public static final String UNSUPPORTED_MEDIA_TYPE = "UNSUPPORTED_MEDIA_TYPE";
	public static final String ARCHIVO_MUY_GRANDE = "ARCHIVO_MUY_GRANDE";
	public static final String INTERNAL_ERROR = "INTERNAL_ERROR";

	public static final String MSG_VALIDACION = "La solicitud tiene datos inválidos.";
	public static final String MSG_SOLICITUD = "No se pudo leer la solicitud. Revisa los datos.";
	public static final String MSG_SIN_SESION = "Tu sesión terminó. Vuelve a iniciar sesión.";
	public static final String MSG_SIN_PERMISO = "No tienes permiso para hacer esto";
	public static final String MSG_NO_ENCONTRADO = "No se encontró lo que buscas.";
	public static final String MSG_CONFLICTO = "No se pudo completar la operación.";
	public static final String MSG_DUPLICADO = "Ya existe un registro con esos datos.";
	public static final String MSG_METODO = "Esta operación no está disponible.";
	public static final String MSG_TIPO_CONTENIDO = "El formato de la solicitud no es válido.";
	public static final String MSG_ARCHIVO_GRANDE = "El archivo pesa más de 5 MB.";
	public static final String MSG_INTERNO = "Ocurrió un error inesperado. Intenta de nuevo.";

	private CodigosError() {
	}
}
