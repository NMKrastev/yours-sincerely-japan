package com.yourssincerelyjapan.media;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.FileSystemUtils;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Makes WebP files by running {@link WebpWorker} as a separate program. Java can't write WebP by itself, and the
 * library that can is not Java code. So the library is not on the site's class path: it lies in the app as two plain
 * files (pom.xml puts them in webp/), copied out for that program only. If it crashes or hangs, the site doesn't notice,
 * and the picture is served as JPEG.
 */
@Component
public class WebpEncoder {

    /** Looks like our JPEGs at 0.85, at about seven tenths of their size. */
    private static final float QUALITY = 0.8f;
    /**
     * For photos full of small details, such as grass or gravel. They make the biggest files, and nobody sees the
     * stronger compression in them. Smooth ones, such as a sky, show it first, so they stay at QUALITY. Each size is
     * judged alone: a smaller one has more detail in each dot, so it is detailed more often.
     */
    private static final float DETAILED_QUALITY = 0.72f;
    /** A photo counts as detailed when its file has more bytes than this for each of its dots. */
    private static final float DETAILED = 0.11f;
    private static final List<String> LIBRARY = List.of("webp-imageio.jar", "kotlin-stdlib.jar");

    private final Duration timeout;
    private Path program;

    @Autowired
    public WebpEncoder() {
        this(Duration.ofSeconds(60));
    }

    WebpEncoder(Duration timeout) {
        this.timeout = timeout;
    }

    /** The pictures as WebP, in the same order. An exception means none could be made; nothing else happens. */
    public synchronized List<byte[]> encode(List<BufferedImage> images) throws IOException {

        final Path folder = Files.createTempDirectory("webp-run");
        try {
            final Path in = folder.resolve("in");
            final Path out = folder.resolve("out");
            final Path errors = folder.resolve("errors");
            writeDots(images, in);

            final ProcessBuilder builder = new ProcessBuilder(command(folder))
                    .directory(folder.toFile())
                    .redirectInput(in.toFile())
                    .redirectOutput(out.toFile())
                    .redirectError(errors.toFile());
            // It needs none of the site's settings, and these include passwords.
            builder.environment().clear();
            waitFor(builder.start(), errors);
            return readFiles(images, out);
        } finally {
            FileSystemUtils.deleteRecursively(folder);
        }
    }

    /** Little memory and one processor core: the site needs them more. */
    List<String> command(Path folder) throws IOException {

        final Path files = program();
        return List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Xmx128m", "-XX:+UseSerialGC", "-XX:ActiveProcessorCount=1", "-XX:TieredStopAtLevel=1",
                "-XX:-CreateCoredumpOnCrash", "-Djava.awt.headless=true", "-Djava.io.tmpdir=" + folder,
                "-cp", files + File.pathSeparator + files.resolve(LIBRARY.get(0)) + File.pathSeparator + files.resolve(LIBRARY.get(1)),
                WebpWorker.class.getName(),
                String.valueOf(QUALITY), String.valueOf(DETAILED_QUALITY), String.valueOf(DETAILED));
    }

    /** The worker and its library, copied out of the app once (and again if the system cleaned them away). */
    private Path program() throws IOException {

        if (this.program == null || !Files.exists(this.program.resolve(LIBRARY.get(0)))) {
            final Path folder = Files.createTempDirectory("webp-program");
            folder.toFile().deleteOnExit();
            final String worker = WebpWorker.class.getName().replace('.', '/') + ".class";
            copy("/" + worker, folder.resolve(worker));
            for (String name : LIBRARY) {
                copy("/webp/" + name, folder.resolve(name));
            }
            this.program = folder;
        }
        return this.program;
    }

    private static void copy(String resource, Path target) throws IOException {

        try (InputStream source = WebpEncoder.class.getResourceAsStream(resource)) {
            if (source == null) {
                throw new IOException(resource + " is missing from the app");
            }
            Files.createDirectories(target.getParent());
            Files.copy(source, target);
        }
    }

    private void waitFor(Process process, Path errors) throws IOException {

        try {
            if (!process.waitFor(this.timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                throw new IOException("The WebP program took longer than " + this.timeout.toSeconds() + " s and was stopped");
            }
            if (process.exitValue() != 0) {
                final String said = new String(Files.readAllBytes(errors), StandardCharsets.UTF_8).strip();
                throw new IOException("The WebP program stopped with code " + process.exitValue() + ": "
                        + said.substring(0, Math.min(500, said.length())));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("The site is stopping", e);
        } finally {
            process.destroyForcibly();
        }
    }

    private static void writeDots(List<BufferedImage> images, Path file) throws IOException {

        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(file)))) {
            out.writeInt(images.size());
            for (BufferedImage image : images) {
                out.writeInt(image.getWidth());
                out.writeInt(image.getHeight());
                for (int y = 0; y < image.getHeight(); y++) {
                    for (int colour : image.getRGB(0, y, image.getWidth(), 1, null, 0, image.getWidth())) {
                        out.write(colour >> 16);
                        out.write(colour >> 8);
                        out.write(colour);
                    }
                }
            }
        }
    }

    private static List<byte[]> readFiles(List<BufferedImage> images, Path file) throws IOException {

        final List<byte[]> files = new ArrayList<>();
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            for (BufferedImage image : images) {
                final int length = in.readInt();
                if (length <= 0 || length > Files.size(file)) {
                    throw new IOException("The WebP program answered with something else than pictures");
                }
                final byte[] webp = in.readNBytes(length);
                check(webp, image);
                files.add(webp);
            }
        }
        return files;
    }

    /** Trust, but look: each answer must be a WebP file that opens and has the size of its picture. */
    private static void check(byte[] webp, BufferedImage image) throws IOException {

        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(webp))) {
            final Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IOException("The WebP program made a file that doesn't open");
            }
            final ImageReader reader = readers.next();
            try {
                reader.setInput(input);
                final BufferedImage made = reader.read(0);
                if (!"webp".equalsIgnoreCase(reader.getFormatName())
                        || made.getWidth() != image.getWidth() || made.getHeight() != image.getHeight()) {
                    throw new IOException("The WebP program made a different picture");
                }
            } finally {
                reader.dispose();
            }
        } catch (RuntimeException e) {
            throw new IOException("The WebP program made a file that doesn't open", e);
        }
    }
}
