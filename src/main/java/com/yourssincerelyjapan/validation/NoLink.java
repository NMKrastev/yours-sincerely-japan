package com.yourssincerelyjapan.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** No web address, email address or phone number, as {@link com.yourssincerelyjapan.utils.NameRules} finds them. */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = NoLinkValidator.class)
public @interface NoLink {

    String message();

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
