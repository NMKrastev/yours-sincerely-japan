package com.yourssincerelyjapan.model.entity;

import com.yourssincerelyjapan.utils.SecretTokens;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "users_account_confirmation")
public class UserAccountConfirmation extends BaseEntity {

    /** Only the hash of the secret in the emailed link, as with a new password or email address. */
    @Column(nullable = false, unique = true)
    private String token;

    /** The secret itself, for the email. Not stored, so only a confirmation that was just made has it. */
    @Transient
    private String secret;

    @Column(name = "created_on", nullable = false)
    private LocalDateTime createdOn;

    @OneToOne(targetEntity = User.class, fetch = FetchType.EAGER)
    @JoinColumn(nullable = false, name = "user_id")
    private User user;

    public UserAccountConfirmation(User user) {
        this.user = user;
        this.createdOn = LocalDateTime.now();
        this.secret = SecretTokens.newToken();
        this.token = SecretTokens.hash(this.secret);
    }
}
