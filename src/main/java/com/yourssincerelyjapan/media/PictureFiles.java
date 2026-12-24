package com.yourssincerelyjapan.media;

import com.yourssincerelyjapan.exception.PicturesBusyException;
import com.yourssincerelyjapan.exception.UnreadablePictureException;
import com.yourssincerelyjapan.model.dto.ImageContentDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.FileSystemUtils;
import org.springframework.web.multipart.MultipartFile;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/** Stores an uploaded picture with its served versions, and finds the version to serve. */
@Component
public class PictureFiles {

    /**
     * The kinds of pictures accepted for dreams. The content type of an upload comes from whoever sent it, so the
     * site never serves a file under it: every served version is a JPEG, PNG or WebP made here.
     */
    public static final Set<String> SERVABLE_IMAGE_TYPES = Set.of("image/png", "image/jpeg", "image/gif", "image/webp");
    /** Each way of making the copies has its own ending, so a change to it makes them all again. */
    private static final String WEBP = ".v2.webp";
    /** How the copies ended before. They are served until the new ones are there. */
    private static final String OLD_WEBP = ".webp";
    private static final Logger LOGGER = LoggerFactory.getLogger(PictureFiles.class);

    private final MediaStorage storage;
    private final ImageResizer resizer;
    private final WebpEncoder webpEncoder;
    /** How many uploads are opened and saved at the same moment. */
    static final int AT_ONCE = 4;
    private static final Duration ROOM_WAIT = Duration.ofSeconds(20);
    private final Semaphore room = new Semaphore(AT_ONCE, true);

    public PictureFiles(MediaStorage storage, ImageResizer resizer, WebpEncoder webpEncoder) {
        this.storage = storage;
        this.resizer = resizer;
        this.webpEncoder = webpEncoder;
    }

    /**
     * Makes the versions of the uploads, then saves them. {@code save} starts the transaction: it must not be there
     * already, because making the versions can take many seconds.
     *
     * <p>Only {@link #AT_ONCE} do this at the same time, so the uploads can't fill the memory or the disk.
     */
    public <T> T prepareAndSave(PictureKind kind, List<MultipartFile> uploads, Function<List<PreparedPicture>, T> save) {

        final List<MultipartFile> files = uploads == null ? List.of()
                : uploads.stream().filter(file -> file != null && !file.isEmpty()).toList();
        if (files.isEmpty()) {
            return save.apply(List.of());
        }
        try {
            if (!this.room.tryAcquire(ROOM_WAIT.toMillis(), TimeUnit.MILLISECONDS)) {
                throw new PicturesBusyException();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PicturesBusyException();
        }
        try {
            final Path folder = Files.createTempDirectory("uploads");
            try {
                final List<PreparedPicture> pictures = new ArrayList<>();
                for (MultipartFile file : files) {
                    pictures.add(this.prepare(kind, file, Files.createTempDirectory(folder, "picture")));
                }
                return save.apply(pictures);
            } finally {
                deleteTemporary(folder);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            this.room.release();
        }
    }

    /** The upload itself went well or not by now, whatever happens here. */
    private static void deleteTemporary(Path folder) {
        try {
            FileSystemUtils.deleteRecursively(folder);
        } catch (IOException e) {
            LOGGER.warn("The temporary folder {} could not be deleted: {}", folder, e.toString());
        }
    }

    private PreparedPicture prepare(PictureKind kind, MultipartFile file, Path folder) throws IOException {
        final Map<ImageSize, EncodedImage> versions = this.resizer.resize(bytes(file), kind);
        if (versions.isEmpty()) {
            throw new UnreadablePictureException(file.getOriginalFilename());
        }
        final List<Path> written = new ArrayList<>();
        for (Map.Entry<ImageSize, EncodedImage> version : versions.entrySet()) {
            written.add(Files.write(folder.resolve(fileName(version.getKey(), version.getValue())), version.getValue().bytes()));
        }
        return new PreparedPicture(file, written);
    }

    /** Writes the original and its versions. If the transaction around it is undone, they are deleted again. */
    public void store(PictureKind kind, long id, PreparedPicture picture) {
        this.storage.deleteAfterRollback(kind, id);
        try {
            for (Path version : picture.versions()) {
                this.storage.write(kind, id, version.getFileName().toString(), Files.readAllBytes(version));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        this.storeOriginal(kind, id, bytes(picture.file()));
    }

    private static String fileName(ImageSize size, EncodedImage image) {
        return size.fileName() + "." + image.extension();
    }

    private static byte[] bytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The same for a file at hand. One that isn't a readable picture is stored without versions. */
    public void store(PictureKind kind, long id, byte[] original) {
        this.storage.deleteAfterRollback(kind, id);
        this.resizer.resize(original, kind).forEach((size, image) -> this.storage.write(kind, id, fileName(size, image), image.bytes()));
        this.storeOriginal(kind, id, original);
    }

    /** Last, so a picture with an original has all its versions: WebpCopies may look at any moment. */
    private void storeOriginal(PictureKind kind, long id, byte[] original) {
        this.storage.write(kind, id, MediaStorage.ORIGINAL, original);
    }

    /**
     * The requested version, or the large one if this kind has no such size. Never the original: it may hold hidden
     * details, such as where the photo was taken.
     */
    public Optional<ImageContentDTO> load(PictureKind kind, long id, ImageSize size) {

        final ImageSize wanted = kind.sizes().containsKey(size) ? size : ImageSize.LARGE;
        // A size added after the picture was uploaded may not be made yet: the large one will do meanwhile.
        return this.storage.find(kind, id, wanted.fileName())
                .or(() -> this.storage.find(kind, id, ImageSize.LARGE.fileName()))
                .flatMap(file -> read(file, file.toString().endsWith(".png") ? "image/png" : "image/jpeg"));
    }

    /**
     * The file as it was uploaded, if it's there. Only for the person who uploaded it: it may hold hidden details,
     * such as where the photo was taken.
     */
    public Optional<Path> original(PictureKind kind, long id) {
        return this.storage.find(kind, id, MediaStorage.ORIGINAL);
    }

    /**
     * Makes the versions this picture is missing (a size added after it was uploaded) from its original.
     * Returns true if any were made.
     */
    public boolean addMissingVersions(PictureKind kind, long id) {
        final Map<ImageSize, Integer> missing = new EnumMap<>(ImageSize.class);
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
            // Deleted while they were made: don't bring its folder back.
            if (!Files.exists(original.get())) {
                this.storage.delete(kind, id);
                return false;
            }
            return !versions.isEmpty();
        } catch (IOException e) {
            LOGGER.warn("Could not read picture {}/{}: {}", kind.folder(), id, e.getMessage());
            return false;
        }
    }

    /**
     * The WebP copy of this version, or of the large one meanwhile if that is lighter than this version's
     * JPEG: browsers keep for a year what they get first.
     */
    public Optional<ImageContentDTO> loadWebp(PictureKind kind, long id, ImageSize size) {
        return this.webpFile(kind, id, size)
                .or(() -> this.webpFile(kind, id, ImageSize.LARGE)
                        .filter(large -> this.storage.find(kind, id, size.fileName())
                                .map(jpeg -> sizeOf(large) < sizeOf(jpeg)).orElse(true)))
                .flatMap(file -> read(file, "image/webp"));
    }

    /** Counts as endless when it was deleted at this moment. */
    private static long sizeOf(Path file) {
        try {
            return Files.size(file);
        } catch (IOException e) {
            return Long.MAX_VALUE;
        }
    }

    private Optional<Path> webpFile(PictureKind kind, long id, ImageSize size) {
        return this.storage.find(kind, id, size.fileName() + WEBP)
                .or(() -> this.storage.find(kind, id, size.fileName() + OLD_WEBP));
    }

    /**
     * Makes the WebP copies that this picture's JPEG versions don't have yet, from its original, so nothing is lost
     * twice. A copy that came out no smaller is not kept. Returns true if any were added.
     */
    public boolean addWebp(PictureKind kind, long id) throws IOException {

        final Map<ImageSize, Integer> missing = new EnumMap<>(ImageSize.class);
        final Map<ImageSize, Path> jpegs = new EnumMap<>(ImageSize.class);
        kind.sizes().forEach((size, side) -> this.storage.find(kind, id, size.fileName())
                .filter(file -> file.toString().endsWith(".jpg"))
                .filter(file -> this.storage.find(kind, id, size.fileName() + WEBP).isEmpty())
                .ifPresent(file -> {
                    missing.put(size, side);
                    jpegs.put(size, file);
                }));
        final Optional<Path> original = this.storage.find(kind, id, MediaStorage.ORIGINAL);
        if (missing.isEmpty() || original.isEmpty()) {
            return false;
        }

        final Map<ImageSize, BufferedImage> scaled = this.resizer.scale(Files.readAllBytes(original.get()), missing);
        if (scaled.isEmpty()) {
            return false;
        }
        final Iterator<byte[]> made = this.webpEncoder.encode(List.copyOf(scaled.values())).iterator();
        boolean added = false;
        for (ImageSize size : scaled.keySet()) {
            final byte[] webp = made.next();
            if (Files.exists(jpegs.get(size)) && webp.length < Files.size(jpegs.get(size))) {
                this.storage.write(kind, id, size.fileName() + WEBP, webp);
                this.storage.deleteFile(kind, id, size.fileName() + OLD_WEBP);
                added = true;
            }
        }
        // Deleted while the copies were made: don't bring its folder back.
        if (!Files.exists(original.get())) {
            this.storage.delete(kind, id);
            return false;
        }
        return added;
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
