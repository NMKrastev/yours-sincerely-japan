package com.yourssincerelyjapan.model.dto;

import java.time.LocalDateTime;
import com.yourssincerelyjapan.model.enums.ReportReason;
import com.yourssincerelyjapan.validation.SomethingWritten;
import com.yourssincerelyjapan.validation.ValidEmail;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.util.List;

import static com.yourssincerelyjapan.constant.DTOValidationMessage.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UserDTO {

    private Long id;

    @SomethingWritten(message = MANDATORY_FIELD)
    @Size(min = 1, max = 30, message = FULL_NAME_LENGTH)
    private String fullName;

    @NotEmpty(message = MANDATORY_FIELD)
    @ValidEmail
    private String email;

    private List<UserRoleDTO> roles;

    @NotNull
    private boolean enabled;

    private ProfilePictureDTO profilePicture;

    private String pendingEmail;

    private LocalDateTime blockedOn;

    private ReportReason blockedReason;

    private boolean postsHidden;

    private String about;

    private boolean commentEmails;

    /** Spaces around them are dropped: a pasted email often has one. */
    public void setFullName(String fullName) {
        this.fullName = fullName == null ? null : fullName.strip();
    }

    public void setEmail(String email) {
        this.email = email == null ? null : email.strip();
    }
}
