package com.yourssincerelyjapan.validation;

import com.yourssincerelyjapan.utils.FormText;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.ReportAsSingleViolation;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Something that can be seen: {@code @NotBlank} takes a no-break space or a zero-width space for text. */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = {})
@ReportAsSingleViolation
@NotNull
@Pattern(regexp = FormText.SOMETHING_WRITTEN)
public @interface SomethingWritten {

    String message();

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
