package com.yourssincerelyjapan.model.dto;

import com.yourssincerelyjapan.validation.SomethingWritten;
import com.yourssincerelyjapan.utils.FormText;
import com.yourssincerelyjapan.utils.PasswordRules;
import com.yourssincerelyjapan.validation.FieldMatch;
import com.yourssincerelyjapan.validation.NoLink;
import com.yourssincerelyjapan.validation.ValidEmail;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;

import static com.yourssincerelyjapan.constant.DTOValidationMessage.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldMatch(first = "password", second = "confirmPassword", message = PASSWORD_DOES_NOT_MATCH)
public class UserRegistrationDTO {

    @SomethingWritten(message = MANDATORY_FIELD)
    @Size(min = 1, max = 30, message = FULL_NAME_LENGTH)
    @NoLink(message = NAME_WITHOUT_LINK)
    private String fullName;

    /** Spaces around the name are dropped, so a name of only spaces counts as empty. */
    public void setFullName(String fullName) {
        this.fullName = fullName == null ? null : FormText.cut(fullName.strip(), 30);
    }

    @NotEmpty(message = MANDATORY_FIELD)
    @ValidEmail
    private String email;

    /** Phone keyboards often add a space after an address. */
    public void setEmail(String email) {
        this.email = email == null ? null : FormText.cut(email.strip(), 255);
    }

    @NotEmpty(message = MANDATORY_FIELD)
    @Size(min = PasswordRules.MIN_LENGTH, max = PasswordRules.MAX_LENGTH, message = PASSWORD_LENGTH)
    @Pattern(regexp = PASSWORD_REGEX, message = PASSWORD_SPECIAL_SYMBOL)
    private String password;

    @NotEmpty(message = MANDATORY_FIELD)
    @Size(min = PasswordRules.MIN_LENGTH, max = PasswordRules.MAX_LENGTH, message = PASSWORD_LENGTH)
    private String confirmPassword;

    private LocalDateTime createdOn;

    private List<UserRoleDTO> roles;

    private MultipartFile profilePicture;
}
