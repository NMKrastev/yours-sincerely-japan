package com.yourssincerelyjapan.model.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UserRegistrationDTOTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private boolean nameAccepted(String name) {
        final UserRegistrationDTO form = new UserRegistrationDTO();
        form.setFullName(name);
        return this.validator.validateProperty(form, "fullName").isEmpty();
    }

    @Test
    void aNameOfOnlySpacesIsRefused() {
        assertThat(nameAccepted("   ")).isFalse();
        assertThat(nameAccepted("")).isFalse();
        assertThat(nameAccepted("Yuki")).isTrue();
    }

    @Test
    void aNameMailProgramsMakeALinkOfIsRefused() {
        for (String bad : new String[]{"win bit.ly/x", "Prize at evil.com", "www.evil.com", "http://1.2.3.4", "1.2.3.4",
                "me@evil.com", "evil．com", "evil。com", "例え.テスト", "evil.\u200bcom", "evil\u2024com", "evil.\u0000com",
                "http://1249763844", "tel:112", "skype:evil?call", "Call +1 800 555 0199", "Call 0888-123-456", "０８８８１２３"}) {
            assertThat(nameAccepted(bad)).as(bad).isFalse();
        }
    }

    @Test
    void usualNamesAreAccepted() {
        for (String good : new String[]{"J. R. Smith", "J.R. Smith", "Dr. Ana Petrova", "Martin King Jr.",
                "Mary-Jane O'Neil", "Никола Кръстев", "山田 花子", "Yuki (ゆき)", "Ana & Leo", "Ravi s/o Kumar", "Yuki1995", "Ana (b. 1990)", "Yuki..."}) {
            assertThat(nameAccepted(good)).as(good).isTrue();
        }
    }

    @Test
    void spacesAroundTheNameAreDropped() {
        final UserRegistrationDTO form = new UserRegistrationDTO();
        form.setFullName("  Yuki Tanaka  ");
        assertThat(form.getFullName()).isEqualTo("Yuki Tanaka");
    }
}
