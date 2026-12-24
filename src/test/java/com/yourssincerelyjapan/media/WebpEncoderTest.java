package com.yourssincerelyjapan.media;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Runs the real WebP program, and programs that crash, hang and answer nonsense in its place. */
@Timeout(120)
class WebpEncoderTest {

    private static BufferedImage picture(int width, int height) {
        final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        final Graphics2D g = image.createGraphics();
        g.setPaint(new GradientPaint(0, 0, new Color(200, 30, 40), width, height, new Color(20, 60, 180)));
        g.fillRect(0, 0, width, height);
        g.dispose();
        return image;
    }

    /** An encoder whose program is this shell command instead. */
    private static WebpEncoder running(String command, Duration timeout) {
        return new WebpEncoder(timeout) {
            @Override
            List<String> command(Path folder) {
                return List.of("/bin/sh", "-c", command);
            }
        };
    }

    private static long leftFolders() throws IOException {
        try (Stream<Path> files = Files.list(Path.of(System.getProperty("java.io.tmpdir")))) {
            return files.filter(file -> file.getFileName().toString().startsWith("webp-run")).count();
        }
    }

    @Test
    void picturesOfAnySizeComeBackAsWebpInTheirOrderAndColours() throws IOException {
        final long before = leftFolders();
        final List<BufferedImage> pictures = List.of(picture(1600, 1067), picture(667, 1000), picture(641, 33), picture(1, 1));

        final List<byte[]> webp = new WebpEncoder().encode(pictures);

        assertThat(webp).hasSize(4);
        for (int i = 0; i < 4; i++) {
            assertThat(new String(webp.get(i), 0, 4)).isEqualTo("RIFF");
            assertThat(new String(webp.get(i), 8, 4)).isEqualTo("WEBP");
            final BufferedImage made = new PictureReader().read(webp.get(i), 0).orElseThrow();
            final BufferedImage wanted = pictures.get(i);
            assertThat(made.getWidth()).isEqualTo(wanted.getWidth());
            assertThat(made.getHeight()).isEqualTo(wanted.getHeight());
            for (int[] at : new int[][] {{0, 0}, {wanted.getWidth() / 2, wanted.getHeight() / 2}, {wanted.getWidth() - 1, wanted.getHeight() - 1}}) {
                final Color is = new Color(made.getRGB(at[0], at[1]));
                final Color was = new Color(wanted.getRGB(at[0], at[1]));
                assertThat(is.getRed()).isCloseTo(was.getRed(), org.assertj.core.data.Offset.offset(12));
                assertThat(is.getGreen()).isCloseTo(was.getGreen(), org.assertj.core.data.Offset.offset(12));
                assertThat(is.getBlue()).isCloseTo(was.getBlue(), org.assertj.core.data.Offset.offset(12));
            }
        }
        assertThat(leftFolders()).isEqualTo(before);
    }

    /** Fine detail, such as grass, hides a stronger compression; smooth pictures keep the better quality. */
    @Test
    void onlyDetailedPicturesAreCompressedMore() throws IOException {
        final BufferedImage grass = new BufferedImage(600, 400, BufferedImage.TYPE_INT_RGB);
        final java.util.Random random = new java.util.Random(7);
        for (int y = 0; y < 400; y++) {
            for (int x = 0; x < 600; x++) {
                final int light = 60 + random.nextInt(120);
                grass.setRGB(x, y, light / 2 << 16 | light << 8 | light / 3);
            }
        }
        final BufferedImage sky = picture(600, 400);

        final List<byte[]> usual = new WebpEncoder().encode(List.of(grass, sky));
        final List<byte[]> better = withArguments("0.8", "0.8", "0.11").encode(List.of(grass, sky));
        final List<byte[]> stronger = withArguments("0.72", "0.72", "0.11").encode(List.of(grass, sky));

        assertThat(usual.get(0)).isEqualTo(stronger.get(0));
        assertThat(usual.get(0).length).isLessThan(better.get(0).length);
        assertThat(usual.get(1)).isEqualTo(better.get(1));
    }

    private static WebpEncoder withArguments(String... arguments) {
        return new WebpEncoder() {
            @Override
            List<String> command(Path folder) throws IOException {
                final List<String> command = super.command(folder);
                final List<String> changed = new java.util.ArrayList<>(command.subList(0, command.size() - 3));
                changed.addAll(List.of(arguments));
                return changed;
            }
        };
    }

    /** The point of the separate program: the site must not be able to load the library, even by accident. */
    @Test
    void theSiteItselfCannotLoadTheLibrary() {
        assertThatThrownBy(() -> Class.forName("com.luciad.imageio.webp.WebPImageWriterSpi"))
                .isInstanceOf(ClassNotFoundException.class);
        assertThat(javax.imageio.ImageIO.getImageWritersByMIMEType("image/webp").hasNext()).isFalse();
    }

    @Test
    void aCrashOfTheProgramIsOnlyAnError() throws IOException {
        final long before = leftFolders();
        for (String crash : List.of("kill -SEGV $$", "kill -ABRT $$", "kill -KILL $$", "echo broken >&2; exit 3")) {
            assertThatThrownBy(() -> running(crash, Duration.ofSeconds(20)).encode(List.of(picture(20, 20))))
                    .isInstanceOf(IOException.class).hasMessageContaining("stopped with code");
        }
        assertThat(leftFolders()).isEqualTo(before);
    }

    @Test
    void aProgramThatHangsIsStopped() {
        final long start = System.nanoTime();
        assertThatThrownBy(() -> running("exec sleep 100", Duration.ofSeconds(1)).encode(List.of(picture(20, 20))))
                .isInstanceOf(IOException.class).hasMessageContaining("was stopped");
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(20));
    }

    @Test
    void answersThatAreNotThePicturesAreRefused() {
        for (String nonsense : List.of("true", "echo hello, this is not a picture", "printf '\\000\\000\\000\\004RIFF'",
                "printf '\\177\\377\\377\\377'", "cat")) {
            assertThatThrownBy(() -> running(nonsense, Duration.ofSeconds(20)).encode(List.of(picture(20, 20))))
                    .as(nonsense).isInstanceOf(IOException.class);
        }
    }

    @Test
    void theProgramDoesNotGetTheSitesPasswords() throws IOException {
        // Fails with what it sees, so the message shows it.
        assertThatThrownBy(() -> running("env >&2; exit 1", Duration.ofSeconds(20)).encode(List.of(picture(20, 20))))
                .hasMessageNotContaining("HOME=").hasMessageNotContaining("JAVA_TOOL_OPTIONS");
    }
}
