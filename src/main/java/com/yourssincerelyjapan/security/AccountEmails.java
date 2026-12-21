package com.yourssincerelyjapan.security;

import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.repository.UserRepository;
import org.springframework.stereotype.Component;

/**
 * Turns an email as someone typed it into the email of the account it signs into, for the limits that count by email.
 * An email with no account is kept as typed.
 * <p>
 * On MySQL {@code ówner@x.com} finds {@code owner@x.com}. Every account's email has only plain letters, digits and
 * signs (the sign-up form takes nothing else), so any other spelling signs in to nothing ({@link #isPlain}) and is
 * counted on its own. If it counted toward the account, a visitor could tell by the pause that the account exists.
 */
@Component
public class AccountEmails {

    private final UserRepository userRepository;

    public AccountEmails(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /** Whether an account can have this email: no accents, no letters of other alphabets, nothing invisible. */
    public static boolean isPlain(String email) {
        return email.chars().allMatch(c -> c > ' ' && c < 127);
    }

    public String limitKey(String typed) {
        if (typed == null || typed.isBlank()) {
            return typed;
        }
        final String email = typed.strip();
        return isPlain(email)
                ? this.userRepository.findByEmailIgnoreCase(email).map(User::getEmail).orElse(email)
                : email;
    }
}
