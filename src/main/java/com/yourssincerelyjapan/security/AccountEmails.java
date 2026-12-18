package com.yourssincerelyjapan.security;

import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.repository.UserRepository;
import org.springframework.stereotype.Component;

/**
 * Turns an email as someone typed it into the email of the account it signs into, for the limits that count by email.
 * <p>
 * The database finds an account by more than one spelling of its email: on MySQL {@code ówner@x.com} finds
 * {@code owner@x.com}. If the limits counted each spelling apart, changing one letter would give a fresh set of tries
 * for the same account. Counting by the account's own email closes that. An email with no account is kept as typed.
 */
@Component
public class AccountEmails {

    private final UserRepository userRepository;

    public AccountEmails(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public String limitKey(String typed) {
        if (typed == null || typed.isBlank()) {
            return typed;
        }
        final String email = typed.trim();
        return this.userRepository.findByEmailIgnoreCase(email).map(User::getEmail).orElse(email);
    }
}
