package com.yourssincerelyjapan.media;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class WebpCopiesTest {

    /** Makes tiny fake copies, and can be told to fail. */
    private static class FakeEncoder extends WebpEncoder {
        private boolean broken;
        private boolean busy;
        private int runs;
        private Runnable meanwhile = () -> { };

        @Override
        public synchronized List<byte[]> encode(List<BufferedImage> images) throws IOException {
            this.runs++;
            this.meanwhile.run();
            if (this.busy) {
                throw new com.yourssincerelyjapan.exception.PicturesBusyException();
            }
            if (this.broken) {
                throw new IOException("crashed");
            }
            return images.stream().map(image -> new byte[] {1}).toList();
        }
    }

    @TempDir private Path dir;
    private final FakeEncoder encoder = new FakeEncoder();
    private MediaStorage storage;
    private PictureFiles files;
    private WebpCopies copies;

    @BeforeEach
    void setUp() throws IOException {
        this.storage = new MediaStorage(this.dir.toString());
        this.files = new PictureFiles(this.storage, new ImageResizer(), this.encoder);
        this.copies = new WebpCopies(this.storage, this.files, true);
    }

    @AfterEach
    void stop() {
        this.copies.destroy();
    }

    private Path webp(long id) {
        return this.dir.resolve("articles/" + id + "/large.webp");
    }

    private void upload(long id) {
        this.files.store(PictureKind.ARTICLE, id, TestImages.jpeg(60, 40));
    }

    @Test
    void oldAndNewPhotosGetCopiesOnce() {
        upload(1);
        upload(2);
        assertThat(this.copies.addAll()).isEqualTo(2);
        assertThat(webp(1)).exists();
        assertThat(this.copies.addAll()).isZero();
        upload(3);
        assertThat(this.copies.addAll()).isEqualTo(1);
        assertThat(this.encoder.runs).isEqualTo(3);
    }

    @Test
    void aPhotoStillBeingStoredIsTakenNextTime() throws IOException {
        upload(1);
        final Path original = this.dir.resolve("articles/1/original");
        final byte[] bytes = Files.readAllBytes(original);
        Files.delete(original);
        assertThat(this.copies.addAll()).isZero();
        Files.write(original, bytes);
        assertThat(this.copies.addAll()).isEqualTo(1);
    }

    @Test
    void afterThreeFailuresItStopsTryingAndJpegsStay() {
        this.encoder.broken = true;
        for (long id = 1; id <= 6; id++) {
            upload(id);
        }
        assertThat(this.copies.addAll()).isZero();
        assertThat(this.copies.addAll()).isZero();
        assertThat(this.encoder.runs).isEqualTo(WebpCopies.MOST_FAILURES);
        assertThat(this.files.loadWebp(PictureKind.ARTICLE, 1, ImageSize.LARGE)).isEmpty();
        assertThat(this.files.load(PictureKind.ARTICLE, 1, ImageSize.LARGE)).isPresent();
    }

    @Test
    void onePhotoThatFailsDoesNotStopTheOthers() {
        this.encoder.broken = true;
        this.encoder.meanwhile = () -> this.encoder.broken = this.encoder.runs == 1;
        upload(1);
        upload(2);
        assertThat(this.copies.addAll()).isEqualTo(1);
        assertThat(webp(2)).exists();
    }

    @Test
    void aPhotoDeletedMeanwhileStaysDeleted() {
        upload(1);
        this.encoder.meanwhile = () -> this.storage.delete(PictureKind.ARTICLE, 1);
        assertThat(this.copies.addAll()).isZero();
        assertThat(this.dir.resolve("articles/1")).doesNotExist();
    }

    @Test
    void aBusySiteIsNotAFailureAndThePhotosAreTriedAgainLater() {
        for (long id = 1; id <= 4; id++) {
            upload(id);
        }
        this.encoder.busy = true;
        for (int round = 0; round < WebpCopies.MOST_FAILURES + 2; round++) {
            assertThat(this.copies.addAll()).isZero();
        }

        this.encoder.busy = false;
        assertThat(this.copies.addAll()).isEqualTo(4);
        assertThat(webp(1)).exists();
        assertThat(webp(4)).exists();
    }
}
