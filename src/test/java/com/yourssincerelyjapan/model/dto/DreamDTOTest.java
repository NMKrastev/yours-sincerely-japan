package com.yourssincerelyjapan.model.dto;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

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

    @Test
    void theDreamsOwnPageShowsEveryName() {

        assertThat(dream("Elena", "Mira", "Daniel", "Ana").meTooParts(true)).hasSize(4)
                .allSatisfy(part -> assertThat(part.memberId()).isNotNull());
    }

    private static String words(String... names) {

        return String.join("", dream(names).meTooParts(false).stream().map(part -> part.name() + part.after()).toList());
    }

    private static DreamDTO dream(String... names) {

        return new DreamDTO(1L, "", null, 1L, "", null, null, null, null, null,
                Arrays.stream(names).map(name -> new DreamDTO.Person(2L, name)).toList(), false, false, false);
    }
}
