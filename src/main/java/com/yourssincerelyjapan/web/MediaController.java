package com.yourssincerelyjapan.web;

import jakarta.servlet.http.HttpServletRequest;
import com.yourssincerelyjapan.media.ImageSize;
import com.yourssincerelyjapan.model.dto.ImageContentDTO;
import com.yourssincerelyjapan.service.MediaService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

import java.time.Duration;
import java.util.Optional;
import java.util.function.Supplier;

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
    public ResponseEntity<byte[]> articlePicture(@PathVariable("id") Long id, HttpServletRequest request) {

        return this.articlePicture(id, ImageSize.LARGE, request);
    }

    /** The wide version (1344 px): article pages on sharp screens of computers, twice the 672 px of the photo there. */
    @GetMapping("/articles/{id}/wide")
    public ResponseEntity<byte[]> articleWidePicture(@PathVariable("id") Long id, HttpServletRequest request) {

        return this.articlePicture(id, ImageSize.WIDE, request);
    }

    /** The medium version (1000 px): article pages on phones and small screens. */
    @GetMapping("/articles/{id}/medium")
    public ResponseEntity<byte[]> articleMediumPicture(@PathVariable("id") Long id, HttpServletRequest request) {

        return this.articlePicture(id, ImageSize.MEDIUM, request);
    }

    /** The card version (640 px): article lists. */
    @GetMapping("/articles/{id}/thumb")
    public ResponseEntity<byte[]> articleThumbnail(@PathVariable("id") Long id, HttpServletRequest request) {

        return this.articlePicture(id, ImageSize.THUMB, request);
    }

    /** The large version (800 px): the profile page. */
    @GetMapping("/profiles/{id}")
    public ResponseEntity<byte[]> profilePicture(@PathVariable("id") Long id, HttpServletRequest request) {

        return this.profilePicture(id, ImageSize.LARGE, request);
    }

    /** The small version (200 px): round pictures next to names. */
    @GetMapping("/profiles/{id}/small")
    public ResponseEntity<byte[]> smallProfilePicture(@PathVariable("id") Long id, HttpServletRequest request) {

        return this.profilePicture(id, ImageSize.SMALL, request);
    }

    private ResponseEntity<byte[]> profilePicture(Long id, ImageSize size, HttpServletRequest request) {

        return serve(this.mediaService.isProfilePictureHidden(id), request,
                () -> this.mediaService.getProfilePicture(id, size));
    }

    private ResponseEntity<byte[]> articlePicture(Long id, ImageSize size, HttpServletRequest request) {

        return serve(this.mediaService.isArticlePictureHidden(id), request, () -> this.load(id, size, request));
    }

    private static ResponseEntity<byte[]> serve(boolean hidden, HttpServletRequest request,
                                                Supplier<Optional<ImageContentDTO>> picture) {

        if (!hidden) {
            return toResponse(picture.get(), CACHE_FOREVER);
        }

        // Hidden from readers: only for admins, and never kept in a cache.
        return request.isUserInRole("ADMIN")
                ? toResponse(picture.get(), CacheControl.noStore())
                : ResponseEntity.notFound().build();
    }

    /**
     * WebP for browsers that say they can show it (all current ones do), JPEG for everything else, such as
     * Facebook's and X's share previews. "Vary" tells caches that the same address has two answers.
     */
    private Optional<ImageContentDTO> load(Long id, ImageSize size, HttpServletRequest request) {

        final String accepted = request.getHeader(HttpHeaders.ACCEPT);
        return Optional.ofNullable(accepted)
                .filter(types -> types.contains("image/webp"))
                .flatMap(types -> this.mediaService.getArticlePictureAsWebp(id, size))
                .or(() -> this.mediaService.getArticlePicture(id, size));
    }

    private static ResponseEntity<byte[]> toResponse(Optional<ImageContentDTO> image, CacheControl cacheControl) {

        return image
                .map(i -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(i.contentType()))
                        .cacheControl(cacheControl)
                        .varyBy(HttpHeaders.ACCEPT)
                        .body(i.data()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
