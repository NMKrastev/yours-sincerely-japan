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
    void spacesAroundTheNameAreDropped() {
        final UserRegistrationDTO form = new UserRegistrationDTO();
        form.setFullName("  Yuki Tanaka  ");
        assertThat(form.getFullName()).isEqualTo("Yuki Tanaka");
    }
}
