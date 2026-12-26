package com.yourssincerelyjapan.model.entity;

import org.hibernate.type.SqlTypes;
import org.hibernate.annotations.JdbcTypeCode;
import com.yourssincerelyjapan.model.enums.ReportReason;
import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import lombok.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "users")
public class User extends BaseEntity {

    public static final int MAX_ABOUT_LENGTH = 300;

    @Column(nullable = false)
    private String fullName;

    @Column(nullable = false, unique = true)
    @Email
    private String email;

    @Column(nullable = false)
    private String password;

    @Column(name = "created_on", nullable = false)
    private LocalDateTime createdOn;

    @Column(name = "modified_on")
    private LocalDateTime modifiedOn;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "users_roles",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id"),
            uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "role_id"}))
    private List<UserRole> roles;

    @OneToOne(fetch = FetchType.LAZY)
    private UserProfilePicture profilePicture;

    @OneToMany(mappedBy = "user")
    @Builder.Default
    private List<Article> articles = new ArrayList<>();

    @OneToMany(mappedBy = "user")
    @Builder.Default
    private List<Comment> comments = new ArrayList<>();

    @Column(name = "enabled")
    private boolean enabled;

    /** New address waiting for confirmation from the link sent to it. */
    @Column(name = "pending_email")
    private String pendingEmail;

    /** SHA-256 hash of the secret in the link sent to the new address; the secret itself is only in the email. */
    @Column(name = "pending_email_token", length = 64, unique = true)
    private String pendingEmailToken;

    @Column(name = "pending_email_requested_on")
    private LocalDateTime pendingEmailRequestedOn;

    /** SHA-256 hash of the secret in the latest "forgot password" link; the secret itself is only in the email. */
    @Column(name = "password_reset_token_hash", length = 64, unique = true)
    private String passwordResetTokenHash;

    @Column(name = "password_reset_requested_on")
    private LocalDateTime passwordResetRequestedOn;

    /** Set while an admin has blocked the member: they can't sign in. */
    @Column(name = "blocked_on")
    private LocalDateTime blockedOn;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "blocked_reason", length = 20)
    private ReportReason blockedReason;

    /** Their stories, comments and dreams are shown to admins only. */
    @Column(name = "posts_hidden", nullable = false)
    private boolean postsHidden;

    /** A few words about themselves, on their public page. */
    @Column(name = "about", length = MAX_ABOUT_LENGTH)
    private String about;

    /** Whether they want an email when somebody comments on their story or replies to them. */
    @Column(name = "comment_emails", nullable = false)
    @Builder.Default
    private boolean commentEmails = true;

    public boolean isBlocked() {
        return this.blockedOn != null;
    }

    /**
     * Forgets a waiting change of email address, so its link stops working. Called when the password changes or is
     * reset and when the member is blocked: someone who knew the old password must not take the account that way.
     */
    public void cancelPendingEmailChange() {
        this.pendingEmail = null;
        this.pendingEmailToken = null;
        this.pendingEmailRequestedOn = null;
    }

    /**
     * Forgets the latest "forgot password" link, so it stops working. Called when it has been used, and when the
     * password or the email address changes: the link may lie in an inbox that no longer belongs to the account.
     * Also when the member is blocked or an admin switches the account off.
     */
    public void cancelPasswordReset() {
        this.passwordResetTokenHash = null;
        this.passwordResetRequestedOn = null;
    }
}
