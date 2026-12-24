package com.yourssincerelyjapan.repository;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StorySearchTest {

    @Test
    void takesTheWordsWithoutSignsAndCapitals() {
        assertThat(StorySearch.words("  Kyoto, 100% (Wi-Fi)! ")).containsExactly("kyoto", "100", "wi", "fi");
        assertThat(StorySearch.words("a_b \\ %")).isEmpty();
        assertThat(StorySearch.words(null)).isEmpty();
    }

    @Test
    void placesAndTagsAreWrittenWithoutAccents() {
        assertThat(StorySearch.words("Kyōto Ōsaka café がぎ")).containsExactly("kyoto", "osaka", "cafe", "がぎ");
    }

    @Test
    void leavesOutThePluralAndRepeatedWords() {
        assertThat(StorySearch.words("temples temple bus express")).containsExactly("temple", "bus", "express");
    }

    @Test
    void keepsSingleJapaneseCharactersAndLimitsTheNumberOfWords() {
        assertThat(StorySearch.words("\u6e29\u6cc9 \u65c5")).containsExactly("\u6e29\u6cc9", "\u65c5");
        assertThat(StorySearch.words("aa bb cc dd ee ff gg hh ii jj")).hasSize(8);
    }
}
