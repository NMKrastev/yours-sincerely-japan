package com.yourssincerelyjapan.media;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** Uploads are opened by a separate program: whatever happens to it, the site only learns "not a readable picture". */
@Timeout(120)
class PictureReaderTest {

    /** A reader whose program is this shell command instead. */
    private static PictureReader running(String command, Duration timeout) {
        return new PictureReader(timeout) {
            @Override
            List<String> command(Path folder, String... arguments) {
                return List.of("/bin/sh", "-c", command);
            }
        };
    }

    private static PictureReader withMemory(String limit) {
        return new PictureReader() {
            @Override
            List<String> command(Path folder, String... arguments) throws IOException {
                return new ArrayList<>(super.command(folder, arguments)).stream()
                        .map(part -> part.startsWith("-Xmx") ? limit : part).toList();
            }
        };
    }

    private static long leftFolders() throws IOException {
        try (Stream<Path> files = Files.list(Path.of(System.getProperty("java.io.tmpdir")))) {
            return files.filter(file -> file.getFileName().toString().startsWith("picture-run")).count();
        }
    }

    @Test
    void coloursAndTransparencyStayAsTheyWere() {
        final BufferedImage grey = new BufferedImage(20, 10, BufferedImage.TYPE_BYTE_GRAY);
        grey.getRaster().setSample(3, 4, 0, 120);
        final BufferedImage glass = new BufferedImage(20, 10, BufferedImage.TYPE_INT_ARGB);
        glass.setRGB(3, 4, new Color(200, 100, 50, 90).getRGB());

        final BufferedImage readGrey = new PictureReader().read(TestImages.encode(grey, "png"), 0).orElseThrow();
        final BufferedImage readGlass = new PictureReader().read(TestImages.encode(glass, "png"), 0).orElseThrow();

        assertThat(readGrey.getColorModel().hasAlpha()).isFalse();
        assertThat(new Color(readGrey.getRGB(3, 4)).getRed()).isEqualTo(120);
        assertThat(readGlass.getRGB(3, 4)).isEqualTo(glass.getRGB(3, 4));
        assertThat(readGlass.getRGB(0, 0) >>> 24).isZero();
        assertThat(readGlass.getWidth()).isEqualTo(20);
        assertThat(readGlass.getHeight()).isEqualTo(10);
    }

    @Test
    void aPictureThatNeedsMoreThanTheProgramHasIsNotReadable() throws IOException {
        final long before = leftFolders();
        final byte[] picture = TestImages.jpeg(5000, 5000);

        assertThat(withMemory("-Xmx24m").read(picture, 0)).isEmpty();
        assertThat(new PictureReader().read(picture, 1600)).isPresent();
        assertThat(leftFolders()).isEqualTo(before);
    }

    @Test
    void aProgramThatCrashesOrHangsIsNotReadable() throws IOException {
        final long before = leftFolders();
        final byte[] picture = TestImages.jpeg(20, 20);
        for (String trouble : List.of("kill -SEGV $$", "kill -KILL $$", "exit 3", "exit 1", "true", "cat",
                "printf '\\177\\377\\377\\377\\177\\377\\377\\377\\001'")) {
            assertThat(running(trouble, Duration.ofSeconds(20)).read(picture, 0)).as(trouble).isEmpty();
        }

        final long start = System.nanoTime();
        assertThat(running("exec sleep 100", Duration.ofSeconds(1)).read(picture, 0)).isEmpty();
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(20));
        assertThat(leftFolders()).isEqualTo(before);
    }

    @Test
    void morePixelsThanAllowedAreNotRead() {
        final byte[] allowed = TestImages.encode(new BufferedImage(7000, 7000, BufferedImage.TYPE_BYTE_BINARY), "png");
        final byte[] tooMany = TestImages.encode(new BufferedImage(7200, 7200, BufferedImage.TYPE_BYTE_BINARY), "png");

        assertThat(new PictureReader().read(allowed, 1600)).isPresent();
        assertThat(new PictureReader().read(tooMany, 1600)).isEmpty();
    }
}
