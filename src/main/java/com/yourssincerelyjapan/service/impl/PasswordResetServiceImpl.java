package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.utils.AfterCommit;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.PasswordResetStatus;
import com.yourssincerelyjapan.repository.ConfirmationRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.security.AttemptLimits;
import com.yourssincerelyjapan.security.UserSignOut;
import com.yourssincerelyjapan.service.EmailService;
import com.yourssincerelyjapan.service.PasswordResetService;
import com.yourssincerelyjapan.utils.PasswordRules;
import com.yourssincerelyjapan.utils.SecretTokens;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

@Service
public class PasswordResetServiceImpl implements PasswordResetService {

    public static final Duration LINK_VALIDITY = Duration.ofHours(1);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final UserSignOut userSignOut;
    private final AttemptLimits attemptLimits;
    private final ConfirmationRepository confirmationRepository;

    public PasswordResetServiceImpl(UserRepository userRepository, PasswordEncoder passwordEncoder,
                                    EmailService emailService, UserSignOut userSignOut,
                                    AttemptLimits attemptLimits, ConfirmationRepository confirmationRepository) {

        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.userSignOut = userSignOut;
        this.attemptLimits = attemptLimits;
        this.confirmationRepository = confirmationRepository;
    }

    @Override
    @Transactional
    public boolean requestReset(String email, String ip) {

        if (this.attemptLimits.isResetBlockedForIp(ip)) {
            return false;
        }

        final String address = email == null ? "" : email.strip();
        if (address.isEmpty()) {
            return true;
        }

        // Counted by the account the email finds, so another spelling of the same email gets no fresh tries.
        final Optional<User> found = this.userRepository.findByEmail(address);
        final String limitKey = found.map(User::getEmail).orElse(address);
        if (!this.attemptLimits.tryResetRequest(limitKey, ip) || found.isEmpty()) {
            // Too many for this email, or no such account: the page still says "check your inbox",
            // so nobody learns who has an account.
            return true;
        }

        final User user = found.get();
        final String token = SecretTokens.newToken();
        user.setPasswordResetTokenHash(SecretTokens.hash(token));
        user.setPasswordResetRequestedOn(LocalDateTime.now());
        this.userRepository.save(user);

        AfterCommit.send(() -> this.emailService.sendPasswordResetLink(user.getFullName(), user.getEmail(), token));
        return true;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isLinkValid(String token) {
        return this.findValid(token).isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Long> memberOf(String token) {
        return this.findValid(token).map(User::getId);
    }

    @Override
    @Transactional
    public PasswordResetStatus resetPassword(String token, String newPassword, String confirmPassword) {

        final Optional<User> found = this.findValid(token);
        if (found.isEmpty()) {
            return PasswordResetStatus.LINK_INVALID;
        }

        if (newPassword == null || !newPassword.equals(confirmPassword)) {
            return PasswordResetStatus.MISMATCH;
        }

        if (!PasswordRules.isStrongEnough(newPassword)) {
            return PasswordResetStatus.TOO_WEAK;
        }

        final User user = found.get();
        user.setPassword(this.passwordEncoder.encode(newPassword));
        user.cancelPasswordReset();
        // Whoever asked to move the account to another address must not finish it with an old link.
        user.cancelPendingEmailChange();
        // The link reached this inbox, which proves the address, just like the sign-up confirmation link.
        user.setEnabled(true);
        user.setModifiedOn(LocalDateTime.now());
        this.userRepository.save(user);
        // The sign-up link isn't needed any more, and the nightly clean-up must not take this for an unconfirmed sign-up.
        this.confirmationRepository.deleteByUserId(user.getId());

        this.userSignOut.everywhere(user.getEmail());
        AfterCommit.send(() -> this.emailService.sendPasswordChangedNotice(user.getFullName(), user.getEmail()));

        return PasswordResetStatus.RESET;
    }

    private Optional<User> findValid(String token) {

        if (token == null || token.isBlank() || token.length() > 100) {
            return Optional.empty();
        }

        return this.userRepository.findByPasswordResetTokenHash(SecretTokens.hash(token))
                .filter(user -> user.getPasswordResetRequestedOn() != null
                        && user.getPasswordResetRequestedOn().plus(LINK_VALIDITY).isAfter(LocalDateTime.now()));
    }
}
