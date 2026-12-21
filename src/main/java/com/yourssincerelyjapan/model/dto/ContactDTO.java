package com.yourssincerelyjapan.model.dto;

import com.yourssincerelyjapan.utils.FormText;
import com.yourssincerelyjapan.validation.SiteEmailMatch;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import static com.yourssincerelyjapan.constant.DTOValidationMessage.*;
import static com.yourssincerelyjapan.constant.DTOValidationMessage.VALID_EMAIL;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ContactDTO {

    @NotEmpty(message = MANDATORY_FIELD)
    @Size(min = 1, max = 30, message = FULL_NAME_LENGTH)
    private String fullName;

    @NotEmpty(message = MANDATORY_FIELD)
    @Size(max = 255, message = VALID_EMAIL)
    @Pattern(regexp = EMAIL_REGEX, message = VALID_EMAIL)
    @SiteEmailMatch
    private String email;

    @NotNull(message = FIELD_MUST_NOT_BE_EMPTY)
    // Something besides spaces, also the wide space of a Japanese keyboard, which @NotBlank lets through.
    @Pattern(regexp = "(?s).*[^\\s\\p{Z}].*", message = FIELD_MUST_NOT_BE_EMPTY)
    @Size(min = 1, message = CONTACT_CONTENT_LENGTH)
    @Size(max = 5000, message = CONTACT_CONTENT_TOO_LONG)
    private String contactContent;

    /** Spaces around the name are dropped, so a name of only spaces counts as empty. */
    public void setFullName(String fullName) {
        this.fullName = fullName == null ? null : FormText.cut(fullName.strip(), 30);
    }

    /** Phone keyboards often add a space after an address. */
    public void setEmail(String email) {
        this.email = email == null ? null : FormText.cut(email.strip(), 255);
    }

    public void setContactContent(String contactContent) {
        this.contactContent = FormText.cutLines(contactContent, 5000);
    }
}
