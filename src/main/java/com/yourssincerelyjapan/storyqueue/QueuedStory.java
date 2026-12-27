package com.yourssincerelyjapan.storyqueue;

import java.util.Optional;
import com.yourssincerelyjapan.model.enums.Prefecture;
import com.yourssincerelyjapan.model.dto.ArticleDTO;
import com.yourssincerelyjapan.model.entity.ArticlePicture;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Reads a prepared story from its folder: {@code story.txt}, and its photos in name order (the first is the
 * cover). The text file starts with {@code Title:} and {@code Category:} lines, then an empty line, then the story.
 * {@code Place:} (a prefecture) and {@code Tags:} lines may stand there as well, and {@code Photo 1:}, {@code Photo 2:}...
 * lines that say what the photos show.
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
        final List<MultipartFile> photos = photos(folder);
        return ArticleDTO
                .builder()
                .title(value(head, "Title"))
                .selected(Stream.of(value(head, "Category").split(","))
                        .map(name -> name.trim().toUpperCase(Locale.ROOT))
                        .toList())
                .place(place(head))
                .tags(line(head, "Tags").orElse(null))
                .content(text.substring(headEnd).strip())
                .uploadImages(photos)
                .newDescriptions(descriptions(head, photos.size()))
                .build();
    }

    private static Prefecture place(String head) throws IOException {

        final Optional<String> name = line(head, "Place");
        if (name.isEmpty()) {
            return null;
        }

        return Prefecture.find(name.get())
                .orElseThrow(() -> new IOException(TEXT_FILE + " names a Place that is not a prefecture: " + name.get()));
    }

    /** A mistake in one of these lines stops the story, so it doesn't go out with a photo described wrongly. */
    private static Map<Integer, String> descriptions(String head, int photos) throws IOException {

        final Map<Integer, String> descriptions = new HashMap<>();
        for (int photo = 1; photo <= photos; photo++) {
            final Optional<String> description = line(head, "Photo " + photo);
            if (description.isPresent()) {
                descriptions.put(photo - 1, description.get());
            }
        }
        if (head.lines().filter(line -> line.startsWith("Photo ")).count() != descriptions.size()) {
            throw new IOException(TEXT_FILE + " describes a photo twice, with nothing, or one that isn't there");
        }
        if (descriptions.values().stream().anyMatch(text -> text.length() > ArticlePicture.MAX_DESCRIPTION_LENGTH)) {
            throw new IOException(TEXT_FILE + " describes a photo in more than " + ArticlePicture.MAX_DESCRIPTION_LENGTH + " characters");
        }
        return descriptions;
    }

    private static String value(String head, String name) throws IOException {

        return line(head, name).orElseThrow(() -> new IOException(TEXT_FILE + " has no " + name));
    }

    private static Optional<String> line(String head, String name) {

        return head.lines()
                .filter(line -> line.startsWith(name + ":"))
                .map(line -> line.substring(name.length() + 1).trim())
                .filter(value -> !value.isEmpty())
                .findFirst();
    }

    private static List<MultipartFile> photos(Path folder) throws IOException {

        final List<Path> files;
        try (Stream<Path> all = Files.list(folder)) {
            files = all.filter(file -> !file.getFileName().toString().startsWith("."))
                    .filter(file -> !file.getFileName().toString().equals(TEXT_FILE))
                    .sorted().toList();
        }

        final List<MultipartFile> photos = new ArrayList<>();
        for (Path file : files) {
            photos.add(new PhotoFile(file.getFileName().toString(), type(file), Files.readAllBytes(file)));
        }
        return photos;
    }

    /** Anything else would be left out without a word, and the story would come out without that photo. */
    private static String type(Path file) throws IOException {

        final String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        if (name.endsWith(".png")) {
            return "image/png";
        }
        if (name.endsWith(".webp")) {
            return "image/webp";
        }
        throw new IOException("the photos must be .jpg, .png or .webp files, not " + file.getFileName());
    }
}
