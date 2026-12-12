package com.yourssincerelyjapan.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * A "keep me signed in" token: one per browser that chose it. The browser's cookie holds the series and the
 * token; the token changes on every automatic sign-in, so a stolen, already used cookie is detected.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "persistent_logins", indexes = @Index(name = "idx_persistent_logins_username", columnList = "username"))
public class RememberMeToken {

    @Id
    @Column(length = 64)
    private String series;

    @Column(nullable = false)
    private String username;

    @Column(nullable = false, length = 64)
    private String token;

    @Column(name = "last_used", nullable = false)
    private LocalDateTime lastUsed;
}
