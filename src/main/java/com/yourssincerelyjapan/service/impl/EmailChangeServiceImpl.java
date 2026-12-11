package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.EmailChangeStatus;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.service.EmailChangeService;
import com.yourssincerelyjapan.service.EmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import static com.yourssincerelyjapan.constant.DTOValidationMessage.EMAIL_REGEX;

@Service
public class EmailChangeServiceImpl implements EmailChangeService {

    /** How long the link sent to the new address works. */
    static final Duration LINK_VALIDITY = Duration.ofHours(24);

    private static final Logger LOGGER = LoggerFactory.getLogger(EmailChangeServiceImpl.class);
    private static final Pattern EMAIL_PATTERN = Pattern.compile(EMAIL_REGEX);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final SessionRegistry sessionRegistry;

    public EmailChangeServiceImpl(UserRepository userRepository, PasswordEncoder passwordEncoder,
                                  EmailService emailService, SessionRegistry sessionRegistry) {

        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.sessionRegistry = sessionRegistry;
    }

    @Override
    @Transactional
    public EmailChangeStatus requestChange(UserDetails principal, String newEmail, String currentPassword) {

        final User user = this.userRepository.findByEmail(principal.getUsername()).orElseThrow();

        if (currentPassword == null || !this.passwordEncoder.matches(currentPassword, user.getPassword())) {
            return EmailChangeStatus.WRONG_PASSWORD;
        }

        final String email = newEmail == null ? "" : newEmail.trim().toLowerCase();

        if (!EMAIL_PATTERN.matcher(email).matches()) {
            return EmailChangeStatus.INVALID_EMAIL;
        }

        if (email.equalsIgnoreCase(user.getEmail())) {
            return EmailChangeStatus.SAME_EMAIL;
        }

        if (this.userRepository.findByEmailIgnoreCase(email).isPresent()) {
            return EmailChangeStatus.EMAIL_TAKEN;
        }

        final String token = UUID.randomUUID().toString();

        user.setPendingEmail(email);
        user.setPendingEmailToken(token);
        user.setPendingEmailRequestedOn(LocalDateTime.now());
        this.userRepository.save(user);

        this.emailService.sendEmailChangeConfirmation(user.getFullName(), email, token);

        return EmailChangeStatus.SENT;
    }

    @Override
    @Transactional
    public EmailChangeStatus confirmChange(String token) {

        final Optional<User> found = token == null || token.isBlank()
                ? Optional.empty()
                : this.userRepository.findByPendingEmailToken(token);

        if (found.isEmpty()) {
            return EmailChangeStatus.LINK_INVALID;
        }

        final User user = found.get();
        final String oldEmail = user.getEmail();
        final String newEmail = user.getPendingEmail();
        final boolean expired = user.getPendingEmailRequestedOn() == null
                || user.getPendingEmailRequestedOn().plus(LINK_VALIDITY).isBefore(LocalDateTime.now());
        final boolean taken = !expired && this.userRepository.findByEmailIgnoreCase(newEmail).isPresent();

        user.setPendingEmail(null);
        user.setPendingEmailToken(null);
        user.setPendingEmailRequestedOn(null);

        if (expired || taken) {
            this.userRepository.save(user);
            return expired ? EmailChangeStatus.LINK_INVALID : EmailChangeStatus.EMAIL_TAKEN;
        }

        user.setEmail(newEmail);
        user.setModifiedOn(LocalDateTime.now());
        this.userRepository.save(user);

        this.signOutEverywhere(oldEmail);
        this.emailService.sendEmailChangedNotice(user.getFullName(), oldEmail, newEmail);

        LOGGER.info("User {} changed their email", user.getId());

        return EmailChangeStatus.CONFIRMED;
    }

    /**
     * Sessions are tied to the old email as the username, so every one of them is ended.
     */
    private void signOutEverywhere(String oldEmail) {

        for (Object principal : this.sessionRegistry.getAllPrincipals()) {
            if (principal instanceof UserDetails details && details.getUsername().equalsIgnoreCase(oldEmail)) {
                this.sessionRegistry.getAllSessions(details, false).forEach(SessionInformation::expireNow);
            }
        }
    }
}
