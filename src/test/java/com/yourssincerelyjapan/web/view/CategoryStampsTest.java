package com.yourssincerelyjapan.web.view;

import com.yourssincerelyjapan.model.enums.CategoryEnum;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.core.io.ClassPathResource;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class CategoryStampsTest {

    private final CategoryStamps stamps = new CategoryStamps();

    @ParameterizedTest
    @EnumSource(CategoryEnum.class)
    void everyCategoryHasItsOwnStampAndColour(CategoryEnum category) throws Exception {
        assertThat(this.stamps.word(category.name())).isNotEqualTo(CategoryStamps.DEFAULT_WORD);
        assertThat(this.stamps.word(category.name().toLowerCase())).isEqualTo(this.stamps.word(category.name()));
        assertThat(new ClassPathResource("static/css/story-card.css").getContentAsString(StandardCharsets.UTF_8))
                .contains("." + this.stamps.cssClass(category.name()));
    }

    /** Checked in two dictionaries: a change here needs the same care. */
    @ParameterizedTest
    @CsvSource({"TRAVEL,旅", "CARS,車", "TIPS,助言", "GUIDES,案内", "FOOD,食べ物", "LIFE,暮らし", "WORK,仕事"})
    void stampsCarryCompleteJapaneseWords(String category, String word) {
        assertThat(this.stamps.word(category)).isEqualTo(word);
    }

    @Test
    void aStoryWithoutACategoryGetsTheJapanStamp() {
        assertThat(this.stamps.word(null)).isEqualTo(CategoryStamps.DEFAULT_WORD);
        assertThat(this.stamps.cssClass(null)).isEqualTo("stamp-default");
        assertThat(this.stamps.cssClass("something-else")).isEqualTo("stamp-default");
    }
}
