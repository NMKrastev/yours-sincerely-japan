package com.yourssincerelyjapan.validation;

import com.yourssincerelyjapan.utils.Tags;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.List;

public class FewTagsValidator implements ConstraintValidator<FewTags, String> {

    @Override
    public boolean isValid(String text, ConstraintValidatorContext context) {

        final List<String> tags = Tags.parse(text);

        return tags.size() <= Tags.MAX_TAGS && tags.stream().allMatch(tag -> tag.length() <= Tags.MAX_LENGTH);
    }
}
