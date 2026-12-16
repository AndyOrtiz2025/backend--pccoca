package gt.pccoca.backend.productos.service;

import gt.pccoca.backend.productos.entity.Imagen;
import gt.pccoca.backend.productos.repository.ImagenRepository;
import gt.pccoca.backend.shared.exception.BusinessException;
import gt.pccoca.backend.shared.media.MediaStorageService;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Fotos de productos: las ve cualquiera con sesión (el empleado las usa al vender). */
@Service
public class ImagenService {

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
}
