package com.yourssincerelyjapan.config;

import com.yourssincerelyjapan.model.enums.CategoryEnum;
import com.yourssincerelyjapan.model.enums.Prefecture;
import com.yourssincerelyjapan.web.view.CategoryStamps;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * The stamps have a small font of their own. A character that isn't in it would make the browser load big files of
 * Kaisei Decol again. To add some, get a new stamps.woff2 with all the characters from Google Fonts
 * (css2?family=Kaisei+Decol:wght@700&text=...) and write them into the unicode-range in fonts.css. Replace the file
 * first: this test reads only the unicode-range.
 */
@SpringBootTest
@AutoConfigureMockMvc
class StampFontTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private CategoryStamps stamps;

    @Test
    void theStampFontHasTheWordsOfAllCategoriesAndPrefectures() throws IOException {
        assertInFont(this.stamps.word(null));
        for (final CategoryEnum category : CategoryEnum.values()) {
            assertInFont(this.stamps.word(category.name()));
        }
        for (final Prefecture prefecture : Prefecture.values()) {
            assertInFont(prefecture.getJapanese());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"regions", "seasons", "manners", "phrases", "good-to-know", "history"})
    void theStampFontHasTheStampsOfTheJapanPages(String page) throws Exception {
        final String html = this.mockMvc.perform(get("/japan/" + page)).andReturn().getResponse().getContentAsString();
        final List<String> words = Pattern.compile("class=\"stamp-face\"[^>]*>([^<]+)<").matcher(html).results()
                .map(found -> found.group(1)).toList();
        assertThat(words).isNotEmpty();
        for (final String word : words) {
            assertInFont(word);
        }
    }

    private static void assertInFont(String word) throws IOException {
        final String css = new ClassPathResource("static/css/fonts.css").getContentAsString(StandardCharsets.UTF_8);
        final Matcher font = Pattern.compile("'Kaisei Stamps'.*unicode-range:([^}]+)}").matcher(css);
        assertThat(font.find()).isTrue();
        final List<String> ranges = List.of(font.group(1).split(","));
        assertThat(word.codePoints()).as(word).allMatch(character -> ranges.stream().anyMatch(range -> {
            final String[] ends = range.substring(2).split("-");
            return character >= Integer.parseInt(ends[0], 16) && character <= Integer.parseInt(ends[ends.length - 1], 16);
        }));
    }
}
