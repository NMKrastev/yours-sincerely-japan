package com.yourssincerelyjapan.utils;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class TagsTest {

    @Test
    void readsWhatWritersType() {
        assertThat(Tags.parse(" Onsen, solo  trip ,,Wi-Fi")).containsExactly("onsen", "solo trip", "wi-fi");
        assertThat(Tags.parse("#onsen #autumn")).containsExactly("onsen", "autumn");
        assertThat(Tags.parse(null)).isEmpty();
        assertThat(Tags.parse(" , - , !!")).isEmpty();
    }

    @Test
    void writesTheSameTagInOneWay() {
        assertThat(Tags.parse("Ky\u014dto, kyoto, KYO\u0304TO")).containsExactly("kyoto");
        // The marks of Japanese letters belong to them: "ga" must not become "ka".
        assertThat(Tags.parse("\u6e29\u6cc9\u3001\u304c")).containsExactly("\u6e29\u6cc9", "\u304c");
        assertThat(Tags.parse("a/b <script>")).containsExactly("a b script");
    }

    @Test
    void answersQuicklyEvenForATagMeantToSlowTheServerDown() {
        final String tag = "a" + "-".repeat(1_000_000) + "b";

        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> assertThat(Tags.parse(tag)).containsExactly(tag));
        assertThat(Tags.parse("- wi-fi --")).containsExactly("wi-fi");
    }
}
