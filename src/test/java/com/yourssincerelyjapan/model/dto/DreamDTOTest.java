package com.yourssincerelyjapan.model.dto;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DreamDTOTest {

    @Test
    void namesAreWrittenAsASentence() {

        assertThat(words()).isEmpty();
        assertThat(words("Elena")).isEqualTo("Elena dreams of this too");
        assertThat(words("Elena", "Mira")).isEqualTo("Elena and Mira dream of this too");
        assertThat(words("Elena", "Mira", "Daniel")).isEqualTo("Elena, Mira and Daniel dream of this too");
        assertThat(words("Elena", "Mira", "Daniel", "Ana")).isEqualTo("Elena, Mira, Daniel and 1 other dream of this too");
        assertThat(words("Elena", "Mira", "Daniel", "Ana", "Ivo")).isEqualTo("Elena, Mira, Daniel and 2 others dream of this too");
    }

    private static String words(String... names) {

        return new DreamDTO(1L, "", null, "", null, null, null, null, null, List.of(names), false, false, false).meTooWords();
    }
}
