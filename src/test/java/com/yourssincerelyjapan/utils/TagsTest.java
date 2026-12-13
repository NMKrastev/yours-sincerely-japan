package com.yourssincerelyjapan.utils;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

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
}
