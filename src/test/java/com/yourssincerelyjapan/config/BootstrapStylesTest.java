package com.yourssincerelyjapan.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The site sends only the part of Bootstrap's stylesheet that it can use, a third of the whole. The whole one is
 * src/test/resources/bootstrap/bootstrap.css. A rule stays if every class in it is a word somewhere in the templates
 * or scripts (Bootstrap's own script too), or in the Java code.
 * <p>
 * A page with a class that wasn't used before makes this test fail: copy target/bootstrap.min.css over
 * src/main/resources/static/css/bootstrap.min.css. The same for a new version of Bootstrap, after replacing the whole one.
 */
class BootstrapStylesTest {

    private static final Pattern WORD = Pattern.compile("[A-Za-z0-9_-]+");
    private static final Pattern CLASS = Pattern.compile("\\.([A-Za-z_-][A-Za-z0-9_-]*)");
    private static final Pattern COMMA_BETWEEN_SELECTORS = Pattern.compile(",(?![^(]*\\))");

    @Test
    void theSiteSendsTheRulesItUses() throws IOException {
        final String whole = new ClassPathResource("bootstrap/bootstrap.css").getContentAsString(StandardCharsets.UTF_8);
        final int start = whole.indexOf("/*!");
        final String licence = whole.substring(start, whole.indexOf("*/", start) + 2);
        final String used = "@charset \"UTF-8\";" + licence + "\n"
                + used(whole.replaceFirst("@charset \"UTF-8\";", "").replaceAll("(?s)/\\*.*?\\*/", ""), words()) + "\n";
        final Path file = Path.of("target", "bootstrap.min.css");
        Files.createDirectories(file.getParent());
        Files.writeString(file, used);

        final Set<String> sent = new ClassPathResource("static/css/bootstrap.min.css").getContentAsString(StandardCharsets.UTF_8)
                .lines().collect(Collectors.toSet());
        assertThat(used.lines().filter(rule -> !sent.contains(rule)))
                .as("rules that static/css/bootstrap.min.css lacks: copy target/bootstrap.min.css over it").isEmpty();
    }

    /** Every word in the templates, the scripts and the Java code: any of them may be a class. */
    private static Set<String> words() throws IOException {
        final Set<String> words = new HashSet<>();
        final PathMatchingResourcePatternResolver files = new PathMatchingResourcePatternResolver();
        for (final String place : new String[]{"classpath:templates/**/*.html", "classpath:static/js/*.js"}) {
            for (final Resource file : files.getResources(place)) {
                addWords(file.getContentAsString(StandardCharsets.UTF_8), words);
            }
        }
        try (Stream<Path> java = Files.walk(Path.of("src", "main", "java"))) {
            for (final Path file : java.filter(path -> path.toString().endsWith(".java")).toList()) {
                addWords(Files.readString(file), words);
            }
        }
        assertThat(words).contains("btn-primary", "modal-backdrop", "carousel-item-start");
        return words;
    }

    private static void addWords(String text, Set<String> words) {
        final Matcher word = WORD.matcher(text);
        while (word.find()) {
            words.add(word.group());
        }
    }

    /** The rules that can apply, one on each line. */
    private static String used(String css, Set<String> words) {
        final StringBuilder kept = new StringBuilder();
        int position = 0;
        while (true) {
            final int open = css.indexOf('{', position);
            if (open < 0) {
                assertThat(css.substring(position)).isBlank();
                return kept.toString().strip();
            }
            int close = open + 1;
            for (int depth = 1; depth > 0; close++) {
                final char c = css.charAt(close);
                depth += c == '{' ? 1 : c == '}' ? -1 : 0;
            }
            final String selector = css.substring(position, open).strip();
            final String body = css.substring(open + 1, close - 1);
            position = close;
            if (selector.startsWith("@media") || selector.startsWith("@supports")) {
                final String inside = used(body, words);
                // On one line, so that a rule is always compared together with its condition.
                inside.lines().forEach(rule -> kept.append(tight(selector)).append('{').append(rule).append("}\n"));
            } else {
                final String selectors = selector.startsWith("@") ? tight(selector)
                        : Arrays.stream(COMMA_BETWEEN_SELECTORS.split(selector)).map(BootstrapStylesTest::tight)
                        .filter(one -> CLASS.matcher(one.replaceAll(":not\\([^)]*\\)", "")).results().allMatch(name -> words.contains(name.group(1))))
                        .collect(Collectors.joining(","));
                if (!selectors.isEmpty()) {
                    kept.append(selectors).append('{').append(tight(body)).append("}\n");
                }
            }
        }
    }

    /** Without the line breaks and the spaces that nothing needs. */
    private static String tight(String css) {
        return css.strip().replaceAll("\\s+", " ").replace("; ", ";").replaceFirst(";$", "");
    }
}
