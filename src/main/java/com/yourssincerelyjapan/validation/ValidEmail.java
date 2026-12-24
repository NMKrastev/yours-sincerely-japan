package com.yourssincerelyjapan.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.ReportAsSingleViolation;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import static com.yourssincerelyjapan.constant.DTOValidationMessage.EMAIL_REGEX;
import static com.yourssincerelyjapan.constant.DTOValidationMessage.VALID_EMAIL;

/**
 * An address the account can really be saved with. The regular expression alone lets more than 64 characters before
 * the @ through, which {@link com.yourssincerelyjapan.model.entity.User} refuses with an error page.
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = {})
@ReportAsSingleViolation
@Size(max = 255)
@Pattern(regexp = EMAIL_REGEX)
@Email
public @interface ValidEmail {

    String message() default VALID_EMAIL;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
