package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.media.ImageSize;
import com.yourssincerelyjapan.model.dto.ImageContentDTO;
import com.yourssincerelyjapan.service.MediaService;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

import java.time.Duration;
import java.util.Optional;

/**
 * Serves article and profile pictures from their own URLs, so pages don't embed them and browsers can cache them.
 * A picture's bytes never change for a given id (a new upload gets a new id), so it can be cached for a long time.
 */
@Controller
@RequestMapping("/media")
public class MediaController {

    private static final CacheControl CACHE_FOREVER = CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable();

    private final MediaService mediaService;

    public MediaController(MediaService mediaService) {
        this.mediaService = mediaService;
    }

    /** The large version: article pages, share previews. */
    @GetMapping("/articles/{id}")
    public ResponseEntity<byte[]> articlePicture(@PathVariable("id") Long id) {

        return toResponse(this.mediaService.getArticlePicture(id, ImageSize.LARGE));
    }

    /** The card version (640 px): article lists. */
    @GetMapping("/articles/{id}/thumb")
    public ResponseEntity<byte[]> articleThumbnail(@PathVariable("id") Long id) {

        return toResponse(this.mediaService.getArticlePicture(id, ImageSize.THUMB));
    }

    /** The large version (800 px): the profile page. */
    @GetMapping("/profiles/{id}")
    public ResponseEntity<byte[]> profilePicture(@PathVariable("id") Long id) {

        return toResponse(this.mediaService.getProfilePicture(id, ImageSize.LARGE));
    }

    /** The small version (200 px): round pictures next to names. */
    @GetMapping("/profiles/{id}/small")
    public ResponseEntity<byte[]> smallProfilePicture(@PathVariable("id") Long id) {

        return toResponse(this.mediaService.getProfilePicture(id, ImageSize.SMALL));
    }

    private static ResponseEntity<byte[]> toResponse(Optional<ImageContentDTO> image) {

        return image
                .map(i -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(i.contentType()))
                        .cacheControl(CACHE_FOREVER)
                        .body(i.data()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
