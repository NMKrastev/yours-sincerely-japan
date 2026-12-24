package com.yourssincerelyjapan.media;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.FileSystemUtils;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Opens uploaded pictures by running {@link PictureReadWorker} as a separate program. Uploads come from strangers, so
 * whatever is wrong with a file, only that one program has the trouble.
 */
class PictureReader {

    /** Pictures larger than this are refused. */
    static final long MAX_PIXELS = 50_000_000L;
    /** Enough for the largest picture allowed, in every format. */
    private static final int MEGABYTES = 512;
    private static final Logger LOGGER = LoggerFactory.getLogger(PictureReader.class);

    private final SideProgram program = new SideProgram(PictureReadWorker.class, MEGABYTES,
            "imageio-webp.jar", "imageio-core.jar", "imageio-metadata.jar", "common-lang.jar", "common-io.jar", "common-image.jar");
    private final Duration timeout;

    PictureReader() {
        // The largest photos take a few seconds; other uploads may be waiting.
        this(Duration.ofSeconds(20));
    }

    PictureReader(Duration timeout) {
        this.timeout = timeout;
    }

    /**
     * The picture, or empty when the file isn't one that the site can read.
     *
     * @param largest the longest side the largest version needs; the picture is read at about that size
     *                (never smaller), skipping the pixels in between. 0 reads it whole.
     */
    Optional<BufferedImage> read(byte[] data, int largest) {

        final Optional<PictureFormat> format = PictureFormat.of(data);
        if (format.isEmpty()) {
            return Optional.empty();
        }
        Path folder = null;
        try {
            folder = Files.createTempDirectory("picture-run");
            final Path in = Files.write(folder.resolve("in"), data);
            final Path out = folder.resolve("out");
            SideProgram.run(this.command(folder, format.get().readerName(), String.valueOf(largest),
                    String.valueOf(MAX_PIXELS)), folder, in, out, this.timeout);
            return dots(out);
        } catch (SideProgram.StoppedException e) {
            LOGGER.warn("A picture could not be opened. {}", e.getMessage());
            return Optional.empty();
        } catch (IOException e) {
            LOGGER.error("The program that opens pictures doesn't work", e);
            return Optional.empty();
        } finally {
            if (folder != null) {
                FileSystemUtils.deleteRecursively(folder.toFile());
            }
        }
    }

    List<String> command(Path folder, String... arguments) throws IOException {
        return this.program.command(folder, arguments);
    }

    private static Optional<BufferedImage> dots(Path file) throws IOException {

        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            final int width = in.readInt();
            if (width == 0) {
                return Optional.empty();
            }
            final int height = in.readInt();
            final boolean transparency = in.readBoolean();
            if (width < 0 || height <= 0 || (long) width * height > MAX_PIXELS
                    || Files.size(file) != 9 + 4L * width * height) {
                throw new IOException("It answered with something else than a picture");
            }
            final int[] row = new int[width];
            final byte[] bytes = new byte[width * 4];
            final BufferedImage picture = new BufferedImage(width, height,
                    transparency ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
            final int[] dots = ((DataBufferInt) picture.getRaster().getDataBuffer()).getData();
            for (int y = 0; y < height; y++) {
                in.readFully(bytes);
                ByteBuffer.wrap(bytes).asIntBuffer().get(row);
                System.arraycopy(row, 0, dots, y * width, width);
            }
            return Optional.of(picture);
        }
    }
}
