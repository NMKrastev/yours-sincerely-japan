package com.yourssincerelyjapan.model.dto;

import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** A made-up text of a million characters is cut when it arrives, and still refused. */
class HugeFormTextTest {

    private static final String HUGE = "x".repeat(1_000_000);

    private static void isRefused(Class<?> form, String field, String value) {
        // Only this field's own rules: a validator made here can't build the ones that need Spring.
        assertThat(Validation.buildDefaultValidatorFactory().getValidator().validateValue(form, field, value))
                .as(field).isNotEmpty();
    }

    @Test
    void signUp() {
        final UserRegistrationDTO form = new UserRegistrationDTO();
        form.setFullName(HUGE);
        form.setEmail(HUGE);
        assertThat(form.getFullName()).hasSize(31);
        assertThat(form.getEmail()).hasSize(256);
        isRefused(UserRegistrationDTO.class, "fullName", form.getFullName());
        isRefused(UserRegistrationDTO.class, "email", form.getEmail());
    }

    @Test
    void report() {
        final ReportDTO form = new ReportDTO();
        form.setNote("line\r\n".repeat(100));
        assertThat(form.getNote()).isEqualTo("line\n".repeat(100));
        form.setNote(HUGE);
        isRefused(ReportDTO.class, "note", form.getNote());
        assertThat(form.getNote()).hasSize(501);
    }

    @Test
    void dream() {
        final DreamFormDTO form = new DreamFormDTO();
        form.setWords(HUGE);
        assertThat(form.getWords()).hasSize(281);
        isRefused(DreamFormDTO.class, "words", form.getWords());
    }

    @Test
    void story() {
        final ArticleDTO form = new ArticleDTO();
        form.setTitle(HUGE);
        form.setTags(HUGE);
        form.setContent(HUGE);
        assertThat(form.getTitle()).hasSize(51);
        assertThat(form.getTags()).hasSize(1001);
        assertThat(form.getContent()).hasSize(100_001);
        isRefused(ArticleDTO.class, "title", form.getTitle());
        isRefused(ArticleDTO.class, "tags", form.getTags());

        // Cut in the middle of the commas, only one tag is left, but that isn't what was sent.
        form.setTags("onsen" + ",".repeat(2000) + "a,b,c,d,e,f");
        isRefused(ArticleDTO.class, "tags", form.getTags());

        // The longest story there can be, with nothing but line breaks, is kept whole.
        form.setContent("\r\n".repeat(50_000));
        assertThat(form.getContent()).hasSize(100_000);
    }
}
