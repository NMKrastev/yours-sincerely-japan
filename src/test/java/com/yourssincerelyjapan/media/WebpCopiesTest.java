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
        return this.dir.resolve("articles/" + id + "/large.v2.webp");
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

    /** Photos from before a change to how copies are made: the old copy is served until the new one is there. */
    @Test
    void oldCopiesStayUntilTheNewOnesAreThere() throws IOException {
        upload(1);
        final Path old = this.dir.resolve("articles/1/large.webp");
        Files.write(old, new byte[] {9});
        assertThat(this.files.loadWebp(PictureKind.ARTICLE, 1, ImageSize.LARGE).orElseThrow().data()).containsExactly(9);

        this.encoder.broken = true;
        assertThat(this.copies.addAll()).isZero();
        assertThat(this.files.loadWebp(PictureKind.ARTICLE, 1, ImageSize.LARGE)).isPresent();

        this.encoder.broken = false;
        assertThat(new WebpCopies(this.storage, this.files, true).addAll()).isEqualTo(1);
        assertThat(this.files.loadWebp(PictureKind.ARTICLE, 1, ImageSize.LARGE).orElseThrow().data()).containsExactly(1);
        assertThat(old).doesNotExist();
    }

    /** A size added later has no copy at first: the large one's is served, not the heavier JPEG. */
    @Test
    void aSizeWithoutACopyYetGetsTheLargeOnes() throws IOException {
        upload(1);
        Files.write(this.dir.resolve("articles/1/large.webp"), new byte[] {9});

        assertThat(this.files.loadWebp(PictureKind.ARTICLE, 1, ImageSize.WIDE).orElseThrow().data()).containsExactly(9);

        // Heavier than the size's own JPEG: then that one is served.
        Files.write(this.dir.resolve("articles/1/large.webp"), new byte[100_000]);
        assertThat(this.files.loadWebp(PictureKind.ARTICLE, 1, ImageSize.WIDE)).isEmpty();
    }

    @Test
    void aPhotoDeletedWhileItsMissingVersionIsMadeStaysDeleted() throws IOException {
        upload(1);
        Files.delete(this.dir.resolve("articles/1/wide.jpg"));
        final PictureFiles slow = new PictureFiles(this.storage, new ImageResizer() {
            @Override
            public java.util.Map<ImageSize, EncodedImage> resize(byte[] data, java.util.Map<ImageSize, Integer> sizes) {
                final java.util.Map<ImageSize, EncodedImage> made = super.resize(data, sizes);
                WebpCopiesTest.this.storage.delete(PictureKind.ARTICLE, 1);
                return made;
            }
        }, this.encoder);

        assertThat(slow.addMissingVersions(PictureKind.ARTICLE, 1)).isFalse();

        assertThat(this.dir.resolve("articles/1")).doesNotExist();
    }

    @Test
    void startingWhileTheSiteStopsIsNoError() {
        this.copies.destroy();
        org.assertj.core.api.Assertions.assertThatCode(this.copies::start).doesNotThrowAnyException();
    }

    /** Each photo is looked at once, so the copies may only start when a size added later is there too. */
    @Test
    void theCopiesStartAfterTheMissingVersions() throws IOException {
        upload(1);
        final Path wide = this.dir.resolve("articles/1/wide.jpg");
        Files.delete(wide);
        final java.util.concurrent.atomic.AtomicBoolean thereAtTheStart = new java.util.concurrent.atomic.AtomicBoolean();
        final WebpCopies started = new WebpCopies(this.storage, this.files, true) {
            @Override
            void start() {
                thereAtTheStart.set(Files.exists(wide));
            }
        };

        new MissingVersions(this.storage, this.files, started).addAllThenWebp();

        assertThat(thereAtTheStart).isTrue();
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
