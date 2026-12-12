package com.yourssincerelyjapan.web.view;

import com.yourssincerelyjapan.model.enums.CategoryEnum;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.core.io.ClassPathResource;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class CategoryStampsTest {

    private final CategoryStamps stamps = new CategoryStamps();

    @ParameterizedTest
    @EnumSource(CategoryEnum.class)
    void everyCategoryHasItsOwnStampAndColour(CategoryEnum category) throws Exception {
        assertThat(this.stamps.kanji(category.name())).hasSize(1);
        assertThat(this.stamps.kanji(category.name().toLowerCase())).isEqualTo(this.stamps.kanji(category.name()));
        assertThat(new ClassPathResource("static/css/story-card.css").getContentAsString(StandardCharsets.UTF_8))
                .contains("." + this.stamps.cssClass(category.name()));
    }

    @Test
    void aStoryWithoutACategoryGetsTheJapanStamp() {
        assertThat(this.stamps.kanji(null)).isEqualTo(CategoryStamps.DEFAULT_KANJI);
        assertThat(this.stamps.cssClass(null)).isEqualTo("stamp-default");
        assertThat(this.stamps.cssClass("something-else")).isEqualTo("stamp-default");
    }
}
