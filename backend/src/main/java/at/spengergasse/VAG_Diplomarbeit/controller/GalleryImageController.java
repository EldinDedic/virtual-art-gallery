package at.spengergasse.VAG_Diplomarbeit.controller;

import at.spengergasse.VAG_Diplomarbeit.service.ImageService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.Duration;

@RestController
@RequiredArgsConstructor
public class GalleryImageController {
    private static final CacheControl CACHE = CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic();
    private final ImageService images;

    @GetMapping("/api/public/gallery-images/{id}")
    public ResponseEntity<Resource> image(@PathVariable long id, WebRequest request) {
        return image(id, request, false);
    }

    @GetMapping("/api/public/gallery-images/{id}/thumbnail")
    public ResponseEntity<Resource> thumbnail(@PathVariable long id, WebRequest request) {
        return image(id, request, true);
    }

    private ResponseEntity<Resource> image(long id, WebRequest request, boolean preview) {
        try {
            var image = images.publicGalleryImage(id, preview);
            if (request.checkNotModified(image.etag())) {
                return ResponseEntity.status(HttpStatus.NOT_MODIFIED)
                        .cacheControl(CACHE).eTag(image.etag()).build();
            }
            return ResponseEntity.ok().cacheControl(CACHE).eTag(image.etag())
                    .contentType(image.type()).body(image.resource());
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Bild nicht gefunden.");
        }
    }
}
