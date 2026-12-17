package gt.pccoca.backend.productos.service;

import gt.pccoca.backend.productos.entity.Imagen;
import gt.pccoca.backend.productos.repository.ImagenRepository;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.media.MediaStorageService;
import gt.pccoca.backend.shared.media.TipoArchivo;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Fotos de productos y de perfil (Paola y Oscar): las ve cualquiera con sesión (el empleado usa
 * las de productos al vender). JPG, PNG o WebP de hasta 2 MB, revisadas por su contenido.
 */
@Service
public class ImagenService {

	public static final int MAX_BYTES = 2 * 1024 * 1024;

	private final ImagenRepository imagenes;
	private final MediaStorageService archivos;

	public ImagenService(ImagenRepository imagenes, MediaStorageService archivos) {
		this.imagenes = imagenes;
		this.archivos = archivos;
	}

	/** La foto y su tipo. Clase (no record): un record con un arreglo compararía la referencia, no el contenido. */
	public static final class Foto {

		private final String tipo;
		private final byte[] datos;

		Foto(String tipo, byte[] datos) {
			this.tipo = tipo;
			this.datos = datos;
		}

		public String tipo() {
			return tipo;
		}

		public byte[] datos() {
			return datos.clone();
		}
	}

	@Transactional(readOnly = true)
	public Foto obtener(UUID id) {
		Imagen imagen = imagenes.findById(id).orElseThrow(() -> BusinessException.notFound("La imagen no existe"));
		return new Foto(imagen.getTipo(), archivos.leer(Imagen.CARPETA, id));
	}

	/** Guarda la foto revisando que de verdad sea JPG, PNG o WebP (por su contenido). */
	@Transactional
	public UUID guardar(byte[] foto) {
		if (foto.length > MAX_BYTES) {
			throw new BusinessException(HttpStatus.CONTENT_TOO_LARGE, "ARCHIVO_MUY_GRANDE", "La foto pesa más de 2 MB");
		}
		String tipo = TipoArchivo.detectar(foto);
		if (!TipoArchivo.esImagen(tipo)) {
			throw BusinessException.badRequest("TIPO_ARCHIVO", "La foto debe ser JPG, PNG o WebP");
		}
		Imagen imagen = imagenes.save(new Imagen(tipo, foto.length));
		archivos.guardar(Imagen.CARPETA, imagen.getId(), foto);
		return imagen.getId();
	}

	/** La foto anterior se borra cuando el cambio ya quedó guardado (si falla, se conserva). */
	@Transactional
	public void borrarDespues(UUID imagenId) {
		if (imagenId == null) {
			return;
		}
		imagenes.deleteById(imagenId);
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				archivos.borrar(Imagen.CARPETA, imagenId);
			}
		});
	}

	/** La dirección con la que el front pide la foto (pasa por su BFF). */
	public static String url(UUID imagenId) {
		return imagenId == null ? null : "/api/imagenes/" + imagenId;
	}
}
