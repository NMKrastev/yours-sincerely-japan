package com.yourssincerelyjapan.storyqueue;

import com.yourssincerelyjapan.model.dto.ArticleDTO;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Reads a prepared story from its folder: {@code story.txt}, and its photos in name order (the first is the
 * cover). The text file starts with {@code Title:} and {@code Category:} lines, then an empty line, then the story.
 */
final class QueuedStory {

    static final String TEXT_FILE = "story.txt";

    private QueuedStory() {
    }

    static ArticleDTO read(Path folder) throws IOException {

        final String text = Files.readString(folder.resolve(TEXT_FILE)).replace("\r\n", "\n");
        final int headEnd = text.indexOf("\n\n");
        if (headEnd < 0) {
            throw new IOException(TEXT_FILE + " needs Title and Category lines, an empty line, then the story");
        }

        final String head = text.substring(0, headEnd);
        return ArticleDTO
                .builder()
                .title(value(head, "Title"))
                .selected(Stream.of(value(head, "Category").split(","))
                        .map(name -> name.trim().toUpperCase(Locale.ROOT))
                        .toList())
                .content(text.substring(headEnd).strip())
                .uploadImages(photos(folder))
                .build();
    }

    private static String value(String head, String name) throws IOException {

        return head.lines()
                .filter(line -> line.startsWith(name + ":"))
                .map(line -> line.substring(name.length() + 1).trim())
                .filter(value -> !value.isEmpty())
                .findFirst()
                .orElseThrow(() -> new IOException(TEXT_FILE + " has no " + name));
    }

    private static List<MultipartFile> photos(Path folder) throws IOException {

        final List<Path> files;
        try (Stream<Path> all = Files.list(folder)) {
            files = all.filter(file -> type(file) != null).sorted().toList();
        }

        final List<MultipartFile> photos = new ArrayList<>();
        for (Path file : files) {
            photos.add(new PhotoFile(file.getFileName().toString(), type(file), Files.readAllBytes(file)));
        }
        return photos;
    }

    private static String type(Path file) {

        final String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.startsWith(".")) {
            return null;
        }
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        return name.endsWith(".png") ? "image/png" : null;
    }
}
