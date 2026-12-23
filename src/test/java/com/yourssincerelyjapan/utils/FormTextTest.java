package com.yourssincerelyjapan.utils;

import org.junit.jupiter.api.Test;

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
}
