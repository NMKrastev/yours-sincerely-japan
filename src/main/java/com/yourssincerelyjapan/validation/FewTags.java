package com.yourssincerelyjapan.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** No more and no longer tags than {@link com.yourssincerelyjapan.utils.Tags} allows. */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = FewTagsValidator.class)
public @interface FewTags {

    String message();

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
