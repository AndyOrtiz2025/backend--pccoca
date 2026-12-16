package gt.pccoca.backend.productos.controller;

import gt.pccoca.backend.productos.service.ImagenService;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/imagenes")
public class ImagenController {

	private final ImagenService imagenes;

	public ImagenController(ImagenService imagenes) {
		this.imagenes = imagenes;
	}

	/** La foto con su tipo real. Cada foto nueva tiene otro id: se puede guardar en caché. */
	@GetMapping("/{id}")
	public ResponseEntity<byte[]> obtener(@PathVariable UUID id) {
		ImagenService.Foto foto = imagenes.obtener(id);
		return ResponseEntity.ok()
				.contentType(MediaType.parseMediaType(foto.tipo()))
				.cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate().immutable())
				.header("X-Content-Type-Options", "nosniff")
				.body(foto.datos());
	}
}
