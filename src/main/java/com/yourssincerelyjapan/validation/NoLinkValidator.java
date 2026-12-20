package com.yourssincerelyjapan.validation;

import com.yourssincerelyjapan.utils.NameRules;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class NoLinkValidator implements ConstraintValidator<NoLink, String> {

    @Override
    public boolean isValid(String text, ConstraintValidatorContext context) {
        return !NameRules.hasLink(text);
    }
}
