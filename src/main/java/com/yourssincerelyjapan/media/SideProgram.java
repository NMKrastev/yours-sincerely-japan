package com.yourssincerelyjapan.media;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * Runs one class of the site as a separate Java program, with its own memory and a time limit. If it crashes, hangs or
 * needs too much memory, the site doesn't notice. Its class and its libraries lie in the app as plain files (pom.xml
 * puts the libraries in side-programs/) and are copied out once.
 */
final class SideProgram {

    private static final String LIBRARIES = "/side-programs/";

    private final Class<?> worker;
    private final int megabytes;
    private final List<String> libraries;
    private Path files;

    SideProgram(Class<?> worker, int megabytes, String... libraries) {
        this.worker = worker;
        this.megabytes = megabytes;
        this.libraries = List.of(libraries);
    }

    /** The program was stopped or gave up, because of what it was given. */
    static final class StoppedException extends IOException {
        StoppedException(String message) {
            super(message);
        }
    }

    /** One processor core at most: the site needs the others. */
    List<String> command(Path folder, String... arguments) throws IOException {

        final Path program = this.files();
        final List<String> command = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Xmx" + this.megabytes + "m", "-XX:+UseSerialGC", "-XX:ActiveProcessorCount=1", "-XX:TieredStopAtLevel=1",
                "-XX:+ExitOnOutOfMemoryError", "-XX:-CreateCoredumpOnCrash", "-Djava.awt.headless=true",
                "-Djava.io.tmpdir=" + folder,
                "-cp", program + this.libraries.stream().map(name -> File.pathSeparator + program.resolve(name))
                        .collect(Collectors.joining()),
                this.worker.getName()));
        command.addAll(List.of(arguments));
        return command;
    }

    /** Runs it to its end, with {@code in} and {@code out} as its input and output. */
    static void run(List<String> command, Path folder, Path in, Path out, Duration timeout) throws IOException {

        final Path errors = folder.resolve("errors");
        final ProcessBuilder builder = new ProcessBuilder(command)
                .directory(folder.toFile())
                .redirectInput(in.toFile())
                .redirectOutput(out.toFile())
                .redirectError(errors.toFile());
        // It needs none of the site's settings, and these include passwords.
        builder.environment().clear();
        final Process process = builder.start();
        try {
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                throw new StoppedException("It took longer than " + timeout.toSeconds() + " s and was stopped");
            }
            final int code = process.exitValue();
            if (code != 0) {
                final String said = new String(Files.readAllBytes(errors), StandardCharsets.UTF_8).strip();
                final String message = "It stopped with code " + code + ": " + said.substring(0, Math.min(500, said.length()));
                // 3: out of memory. From 128: stopped by the system, such as after a crash.
                throw code == 3 || code >= 128 ? new StoppedException(message) : new IOException(message);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("The site is stopping", e);
        } finally {
            process.destroyForcibly();
        }
    }

    /** The worker and its libraries, copied out of the app once (and again if the system cleaned them away). */
    private synchronized Path files() throws IOException {

        final String workerFile = this.worker.getName().replace('.', '/') + ".class";
        if (this.files == null || !Files.exists(this.files.resolve(workerFile))
                || !this.libraries.stream().allMatch(name -> Files.exists(this.files.resolve(name)))) {
            final Path folder = Files.createTempDirectory("side-program");
            folder.toFile().deleteOnExit();
            copy("/" + workerFile, folder.resolve(workerFile));
            for (String name : this.libraries) {
                copy(LIBRARIES + name, folder.resolve(name));
            }
            this.files = folder;
        }
        return this.files;
    }

    private static void copy(String resource, Path target) throws IOException {

        try (InputStream source = SideProgram.class.getResourceAsStream(resource)) {
            if (source == null) {
                throw new IOException(resource + " is missing from the app");
            }
            Files.createDirectories(target.getParent());
            Files.copy(source, target);
        }
    }
}
