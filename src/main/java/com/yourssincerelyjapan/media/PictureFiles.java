package com.yourssincerelyjapan.media;

import com.yourssincerelyjapan.model.dto.ImageContentDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Stores an uploaded picture with its served versions, and finds the version to serve. */
@Component
public class PictureFiles {

    /**
     * The content type of an original comes from whoever uploaded it. Only these are ever served, so an
     * upload labelled text/html or image/svg+xml can never run as a page or script on this site.
     */
    public static final Set<String> SERVABLE_IMAGE_TYPES = Set.of("image/png", "image/jpeg", "image/gif", "image/webp");
    private static final Logger LOGGER = LoggerFactory.getLogger(PictureFiles.class);

    private final MediaStorage storage;
    private final ImageResizer resizer;

    public PictureFiles(MediaStorage storage, ImageResizer resizer) {
        this.storage = storage;
        this.resizer = resizer;
    }

    /** Writes the original and its versions. Returns how many versions could be made (0 if not a readable picture). */
    public int store(PictureKind kind, long id, byte[] original) {
        this.storage.write(kind, id, MediaStorage.ORIGINAL, original);
        final Map<ImageSize, EncodedImage> versions = this.resizer.resize(original, kind);
        versions.forEach((size, image) ->
                this.storage.write(kind, id, size.fileName() + "." + image.extension(), image.bytes()));
        if (versions.isEmpty()) {
            LOGGER.info("Picture {}/{} could not be resized; its original will be served if it is an image", kind.folder(), id);
        }
        return versions.size();
    }

    /**
     * The requested version; the large one if this kind has no such size; the original (only if its type is a
     * safe image type) when no versions could be made.
     */
    public Optional<ImageContentDTO> load(PictureKind kind, long id, ImageSize size, String originalType) {

        final ImageSize wanted = kind.sizes().containsKey(size) ? size : ImageSize.LARGE;
        // A size added after the picture was uploaded may not be made yet: the large one will do meanwhile.
        final Optional<Path> version = this.storage.find(kind, id, wanted.fileName())
                .or(() -> this.storage.find(kind, id, ImageSize.LARGE.fileName()));
        if (version.isPresent()) {
            final String name = version.get().getFileName().toString();
            return read(version.get(), name.endsWith(".png") ? "image/png" : "image/jpeg");
        }

        final String type = normalizeType(originalType);
        if (type == null || !SERVABLE_IMAGE_TYPES.contains(type)) {
            return Optional.empty();
        }
        return this.storage.find(kind, id, MediaStorage.ORIGINAL).flatMap(file -> read(file, type));
    }

    /**
     * Makes the versions this picture is missing (a size added after it was uploaded) from its original.
     * Returns true if any were made.
     */
    public boolean addMissingVersions(PictureKind kind, long id) {
        final Map<ImageSize, Integer> missing = new java.util.EnumMap<>(ImageSize.class);
        kind.sizes().forEach((size, side) -> {
            if (this.storage.find(kind, id, size.fileName()).isEmpty()) {
                missing.put(size, side);
            }
        });
        // No large version means the original couldn't be resized when it was uploaded: don't try again.
        if (missing.isEmpty() || missing.containsKey(ImageSize.LARGE)) {
            return false;
        }
        final Optional<Path> original = this.storage.find(kind, id, MediaStorage.ORIGINAL);
        if (original.isEmpty()) {
            return false;
        }
        try {
            final Map<ImageSize, EncodedImage> versions = this.resizer.resize(Files.readAllBytes(original.get()), missing);
            versions.forEach((size, image) ->
                    this.storage.write(kind, id, size.fileName() + "." + image.extension(), image.bytes()));
            return !versions.isEmpty();
        } catch (IOException e) {
            LOGGER.warn("Could not read picture {}/{}: {}", kind.folder(), id, e.getMessage());
            return false;
        }
    }

    public static String normalizeType(String type) {
        if (type == null) {
            return null;
        }
        final String normalized = type.trim().toLowerCase(Locale.ROOT);
        return normalized.equals("image/jpg") ? "image/jpeg" : normalized;
    }

    private static Optional<ImageContentDTO> read(Path file, String contentType) {
        try {
            return Optional.of(new ImageContentDTO(contentType, Files.readAllBytes(file)));
        } catch (IOException e) {
            LOGGER.warn("Could not read picture {}: {}", file, e.getMessage());
            return Optional.empty();
        }
    }
}
