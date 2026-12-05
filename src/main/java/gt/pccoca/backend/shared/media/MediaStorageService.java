package gt.pccoca.backend.shared.media;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Archivos en disco (como en OmniRetail): {@code MEDIA_STORAGE_PATH}/{carpeta}/{uuid}. El nombre
 * en disco es siempre el UUID, nunca el que subió la persona, así que no hay rutas raras.
 * En producción la carpeta es un volumen de Docker.
 */
@Service
public class MediaStorageService {

	private final Path raiz;

	public MediaStorageService(@Value("${pccoca.media.ruta}") String ruta) {
		this.raiz = Path.of(ruta).toAbsolutePath().normalize();
	}

	public void guardar(String carpeta, UUID id, byte[] datos) {
		try {
			Path destino = ruta(carpeta, id);
			Files.createDirectories(destino.getParent());
			Files.write(destino, datos);
		} catch (IOException ex) {
			throw new UncheckedIOException("No se pudo guardar el archivo", ex);
		}
	}

	public byte[] leer(String carpeta, UUID id) {
		try {
			return Files.readAllBytes(ruta(carpeta, id));
		} catch (IOException ex) {
			throw new UncheckedIOException("No se pudo leer el archivo", ex);
		}
	}

	public void borrar(String carpeta, UUID id) {
		try {
			Files.deleteIfExists(ruta(carpeta, id));
		} catch (IOException ex) {
			throw new UncheckedIOException("No se pudo borrar el archivo", ex);
		}
	}

	private Path ruta(String carpeta, UUID id) {
		if (!carpeta.matches("[a-z-]+")) {
			throw new IllegalArgumentException("Carpeta no válida");
		}
		return raiz.resolve(carpeta).resolve(id.toString());
	}
}
