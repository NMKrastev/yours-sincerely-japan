package com.yourssincerelyjapan.security;

import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.utils.SecretTokens;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

/**
 * Remembers, in a cookie, that a browser has signed in to an account before. Such a browser gets its own count of
 * wrong passwords, so a stranger who keeps typing wrong ones for somebody's email can't lock the owner out.
 * <p>
 * The cookie only changes which count is used: it never signs anyone in. It is signed with the account's stored
 * password hash, which never leaves the server, so nobody can make one up, and a new password ends the old ones.
 * Each account has a cookie of its own, so two accounts used in one browser are both safe.
 */
@Component
public class KnownBrowsers {

    /** Followed by the member's id. */
    static final String COOKIE = "known-browser-";
    static final Duration VALIDITY = Duration.ofDays(180);

    private final UserRepository userRepository;

    public KnownBrowsers(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /** Call this only when the person has just proved that the account is theirs. */
    public void remember(Long memberId, HttpServletRequest request, HttpServletResponse response) {

        this.userRepository.findById(memberId).ifPresent(user -> {
            final String text = user.getId() + "." + SecretTokens.newToken() + "."
                    + Instant.now().plus(VALIDITY).getEpochSecond();

            final Cookie cookie = new Cookie(COOKIE + user.getId(), text + "." + sign(text, user));
            cookie.setPath(request.getContextPath() + "/users");
            cookie.setMaxAge((int) VALIDITY.toSeconds());
            cookie.setHttpOnly(true);
            cookie.setSecure(request.isSecure());
            cookie.setAttribute("SameSite", "Lax");
            response.addCookie(cookie);
        });
    }

    /** The key to count this browser's wrong passwords by, if it has signed in to the account of this email before. */
    public Optional<String> find(HttpServletRequest request, String email) {

        if (email == null || email.isBlank() || request.getCookies() == null) {
            return Optional.empty();
        }

        final List<Cookie> known = Arrays.stream(request.getCookies())
                .filter(cookie -> cookie.getName().startsWith(COOKIE)).toList();
        if (known.isEmpty()) {
            return Optional.empty();
        }

        return this.userRepository.findByEmailIgnoreCase(email.strip())
                .flatMap(user -> known.stream()
                        .filter(cookie -> cookie.getName().equals(COOKIE + user.getId())).findFirst()
                        .flatMap(cookie -> check(cookie.getValue(), user)));
    }

    private static Optional<String> check(String value, User user) {

        final String[] parts = value == null ? new String[0] : value.split("\\.", -1);
        if (parts.length != 4 || !parts[0].equals(String.valueOf(user.getId()))) {
            return Optional.empty();
        }

        final String text = parts[0] + "." + parts[1] + "." + parts[2];
        if (!MessageDigest.isEqual(sign(text, user).getBytes(StandardCharsets.UTF_8),
                parts[3].getBytes(StandardCharsets.UTF_8))) {
            return Optional.empty();
        }

        // Signed by us, so it is a number.
        return Instant.ofEpochSecond(Long.parseLong(parts[2])).isAfter(Instant.now())
                // Hashed, because the limits don't tell capitals from small letters and the cookie does.
                ? Optional.of(SecretTokens.hash(text))
                : Optional.empty();
    }

    static String sign(String text, User user) {
        try {
            final Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(user.getPassword().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal((COOKIE + text).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
