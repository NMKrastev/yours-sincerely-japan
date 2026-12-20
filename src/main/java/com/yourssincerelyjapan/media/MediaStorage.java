package com.yourssincerelyjapan.media;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * The folder where pictures are kept: {@code <dir>/articles/<id>/} and {@code <dir>/profiles/<id>/}, each with
 * the uploaded {@code original} and the served versions ({@code large.jpg}, {@code thumb.jpg}...).
 * On the server the folder is a Docker volume, included in the nightly backup.
 */
@Component
public class MediaStorage {

    private static final Logger LOGGER = LoggerFactory.getLogger(MediaStorage.class);
    static final String ORIGINAL = "original";

    private final Path root;

    public MediaStorage(@Value("${yours.sincerely.japan.media.dir:media}") String dir) throws IOException {
        this.root = Path.of(dir).toAbsolutePath().normalize();
        Files.createDirectories(this.root);
    }

    public Path root() {
        return this.root;
    }

    /** Writes a file completely, then moves it into place, so a half-written picture is never served. */
    public void write(PictureKind kind, long id, String fileName, byte[] bytes) {
        final Path folder = folderOf(kind, id);
        try {
            Files.createDirectories(folder);
            final Path temp = Files.createTempFile(folder, fileName, ".part");
            Files.write(temp, bytes);
            Files.move(temp, folder.resolve(fileName), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not store picture " + kind.folder() + "/" + id, e);
        }
    }

    /** The file with this name, or with this name plus .jpg or .png. */
    public Optional<Path> find(PictureKind kind, long id, String baseName) {
        final Path folder = folderOf(kind, id);
        for (String name : new String[]{baseName + ".jpg", baseName + ".png", baseName}) {
            final Path file = folder.resolve(name);
            if (Files.isRegularFile(file)) {
                return Optional.of(file);
            }
        }
        return Optional.empty();
    }

    /** Deletes one file of a picture, if it's there. */
    public void deleteFile(PictureKind kind, long id, String fileName) {
        try {
            Files.deleteIfExists(folderOf(kind, id).resolve(fileName));
        } catch (IOException e) {
            LOGGER.warn("Could not delete {} of picture {}/{}: {}", fileName, kind.folder(), id, e.getMessage());
        }
    }

    /** Deletes the picture's folder once the database change that removed it is committed. */
    public void deleteAfterCommit(PictureKind kind, long id) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    delete(kind, id);
                }
            });
        } else {
            delete(kind, id);
        }
    }

    /**
     * Files aren't part of a database transaction: if the one that saves this picture is undone, for whatever reason,
     * its folder has to go too. Otherwise the photo would stay on the disk, and nobody would know of it.
     */
    public void deleteAfterRollback(PictureKind kind, long id) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                // Not only "rolled back": when the commit itself fails, Spring may say "unknown".
                if (status != STATUS_COMMITTED) {
                    delete(kind, id);
                }
            }
        });
    }

    public void delete(PictureKind kind, long id) {
        final Path folder = folderOf(kind, id);
        if (!Files.exists(folder)) {
            return;
        }
        try (Stream<Path> files = Files.walk(folder)) {
            files.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException e) {
                    LOGGER.warn("Could not delete {}: {}", path, e.getMessage());
                }
            });
        } catch (IOException e) {
            LOGGER.warn("Could not delete picture folder {}: {}", folder, e.getMessage());
        }
    }

    /** The ids of the pictures of this kind that have a folder on disk. */
    public List<Long> ids(PictureKind kind) {
        final Path folder = this.root.resolve(kind.folder());
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> folders = Files.list(folder)) {
            return folders.map(path -> path.getFileName().toString())
                    .filter(name -> name.matches("\\d{1,18}"))
                    .map(Long::valueOf)
                    .sorted()
                    .toList();
        } catch (IOException e) {
            LOGGER.warn("Could not list {}: {}", folder, e.getMessage());
            return List.of();
        }
    }

    private Path folderOf(PictureKind kind, long id) {
        return this.root.resolve(kind.folder()).resolve(Long.toString(id));
    }
}
