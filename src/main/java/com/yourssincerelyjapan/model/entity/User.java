package com.yourssincerelyjapan.model.entity;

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
            inverseJoinColumns = @JoinColumn(name = "role_id"))
    private List<UserRole> roles;

    @OneToOne(fetch = FetchType.LAZY)
    private UserProfilePicture profilePicture;

    @OneToMany(mappedBy = "user")
    private List<Article> articles = new ArrayList<>();

    @OneToMany(mappedBy = "user")
    private List<Comment> comments = new ArrayList<>();

    @Column(name = "enabled")
    private boolean enabled = false;

    /** New address waiting for confirmation from the link sent to it. */
    @Column(name = "pending_email")
    private String pendingEmail;

    @Column(name = "pending_email_token", length = 64, unique = true)
    private String pendingEmailToken;

    @Column(name = "pending_email_requested_on")
    private LocalDateTime pendingEmailRequestedOn;

    /** SHA-256 hash of the secret in the latest "forgot password" link; the secret itself is only in the email. */
    @Column(name = "password_reset_token_hash", length = 64, unique = true)
    private String passwordResetTokenHash;

    @Column(name = "password_reset_requested_on")
    private LocalDateTime passwordResetRequestedOn;

}
