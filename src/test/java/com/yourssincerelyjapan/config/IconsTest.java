package com.yourssincerelyjapan.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** icons.css holds only the icons the pages use: an icon without a shape there would show as a plain square. */
class IconsTest {

    private static final Pattern USED = Pattern.compile("\\bfa-(solid|regular|brands) fa-([a-z0-9-]+)");
    private static final Pattern DRAWN = Pattern.compile("\\.fa-(solid|regular|brands)\\.fa-([a-z0-9-]+) \\{");
    private static final Pattern OLD_NAMES = Pattern.compile("\\b(fa|fas|far|fab) fa-|fontawesome\\.com");

    @Test
    void everyIconOnThePagesHasItsShapeAndNoShapeIsLeftOver() throws IOException {
        final Set<String> used = new TreeSet<>();
        for (final String files : new String[] {"classpath:/templates/**/*.html", "classpath:/static/js/**/*.js"}) {
            for (final Resource file : new PathMatchingResourcePatternResolver().getResources(files)) {
                final String text = file.getContentAsString(StandardCharsets.UTF_8);
                assertThat(OLD_NAMES.matcher(text).find()).as("Old icon names in " + file.getFilename()).isFalse();
                used.addAll(icons(USED, text));
            }
        }
        final String css = new ClassPathResource("static/css/icons.css").getContentAsString(StandardCharsets.UTF_8);

        assertThat(used).isNotEmpty().isEqualTo(icons(DRAWN, css));
    }

    private static Set<String> icons(Pattern pattern, String text) {
        final Set<String> found = new TreeSet<>();
        pattern.matcher(text).results().forEach(icon -> found.add(icon.group(1) + " " + icon.group(2)));
        return found;
    }
}
