package com.yourssincerelyjapan.utils;

import com.yourssincerelyjapan.validation.SomethingWritten;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class FormTextTest {

    /** Takes two characters, as most emoji do. */
    private static final String FAN = "\uD83E\uDEAD";

    @Test
    void aTextWithinTheLimitStaysAsItIs() {
        assertThat(FormText.cut("Kyoto", 5)).isEqualTo("Kyoto");
        assertThat(FormText.start("Kyoto", 5)).isEqualTo("Kyoto");
        assertThat(FormText.cut(null, 5)).isNull();
    }

    @Test
    void aTooLongTextIsCutAndStillTooLong() {
        assertThat(FormText.cut("Kyoto in the rain", 5)).isEqualTo("Kyoto ");
        assertThat(FormText.start("Kyoto in the rain", 5)).isEqualTo("Kyoto");
    }

    @Test
    void anEmojiIsNeverCutInHalf() {
        assertThat(FormText.cut("Kyoto" + FAN + " in the rain", 5)).isEqualTo("Kyoto" + FAN);
        assertThat(FormText.start("Kyot" + FAN + " in the rain", 5)).isEqualTo("Kyot");
        assertThat(FormText.start("Kyo" + FAN + " in the rain", 5)).isEqualTo("Kyo" + FAN);
        assertThat(FormText.start(FAN, 1)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\n\t", "\u3000", "\u00A0", "\u200B", " \u200B\u2060\u00A0 ", "\u0007"})
    void spacesAndInvisibleCharactersAreNothingWritten(String text) {
        assertThat(FormText.isEmpty(text)).isTrue();
        assertThat(FormText.isEmpty(null)).isTrue();
        assertThat(problems(text)).isEqualTo(1);
        assertThat(problems(null)).isEqualTo(1);
    }

    /** The last one is an emoji that Java 21 doesn't know yet. */
    @ParameterizedTest
    @ValueSource(strings = {"a", "\n  \u200Ba\n", "\u306E", "\u0416", "\u2764\uFE0F",
            "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67", FAN, "\uD83E\uDEE9"})
    void anythingYouCanSeeIsSomethingWritten(String text) {
        assertThat(FormText.isEmpty(text)).isFalse();
        assertThat(problems(text)).isZero();
    }

    private record Form(@SomethingWritten(message = "empty") String text) {
    }

    private static int problems(String text) {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            return factory.getValidator().validate(new Form(text)).size();
        }
    }
}
