package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.utils.AfterCommit;
import com.yourssincerelyjapan.security.AttemptLimits;
import com.yourssincerelyjapan.security.OwnPasswordCheck;
import com.yourssincerelyjapan.model.dto.UserRegistrationDTO;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.EmailChangeStatus;
import com.yourssincerelyjapan.repository.EmailRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.service.EmailChangeService;
import com.yourssincerelyjapan.service.EmailService;
import jakarta.validation.Validator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.userdetails.UserDetails;
import com.yourssincerelyjapan.security.UserSignOut;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

import com.yourssincerelyjapan.utils.SecretTokens;


@Service
public class EmailChangeServiceImpl implements EmailChangeService {

    /** How long the link sent to the new address works. */
    public static final Duration LINK_VALIDITY = Duration.ofHours(24);

    private static final Logger LOGGER = LoggerFactory.getLogger(EmailChangeServiceImpl.class);

    private final UserRepository userRepository;
    private final OwnPasswordCheck ownPasswordCheck;
    private final AttemptLimits attemptLimits;
    private final EmailService emailService;
    private final UserSignOut userSignOut;
    private final EmailRepository emailRepository;
    private final Validator validator;

    public EmailChangeServiceImpl(UserRepository userRepository, OwnPasswordCheck ownPasswordCheck,
                                  AttemptLimits attemptLimits,
                                  EmailService emailService, UserSignOut userSignOut,
                                  EmailRepository emailRepository, Validator validator) {

        this.userRepository = userRepository;
        this.ownPasswordCheck = ownPasswordCheck;
        this.attemptLimits = attemptLimits;
        this.emailService = emailService;
        this.userSignOut = userSignOut;
        this.emailRepository = emailRepository;
        this.validator = validator;
    }

    @Override
    @Transactional
    public EmailChangeStatus requestChange(UserDetails principal, String newEmail, String currentPassword) {

        final User user = this.userRepository.findByEmail(principal.getUsername()).orElseThrow();

        switch (this.ownPasswordCheck.check(user, currentPassword)) {
            case WRONG -> { return EmailChangeStatus.WRONG_PASSWORD; }
            case TOO_MANY -> { return EmailChangeStatus.TOO_MANY_PASSWORDS; }
            case RIGHT -> { }
        }

        final String email = newEmail == null ? "" : newEmail.strip().toLowerCase();

        // The same rules as when signing up.
        if (!this.validator.validateValue(UserRegistrationDTO.class, "email", email).isEmpty()) {
            return EmailChangeStatus.INVALID_EMAIL;
        }

        if (email.equalsIgnoreCase(user.getEmail())) {
            return EmailChangeStatus.SAME_EMAIL;
        }

        // Each link is an email to an address nobody has confirmed, maybe a stranger's.
        if (!this.attemptLimits.tryEmailChange(user.getId())) {
            return EmailChangeStatus.TOO_MANY_LINKS;
        }

        final String token = SecretTokens.newToken();

        user.setPendingEmail(email);
        // Only the hash: a copy of the database can't be used to open the link.
        user.setPendingEmailToken(SecretTokens.hash(token));
        user.setPendingEmailRequestedOn(LocalDateTime.now());
        this.userRepository.save(user);

        // The page says "sent" either way, so nobody learns which addresses have an account. An address that has one
        // gets an email saying so, without the link.
        this.userRepository.findByEmailIgnoreCase(email).ifPresentOrElse(
                member -> {
                    if (this.attemptLimits.tryAccountExistsNotice(member.getEmail())) {
                        AfterCommit.send(() ->
                                this.emailService.sendAccountExistsNotice(member.getFullName(), member.getEmail()));
                    }
                },
                () -> AfterCommit.send(() ->
                        this.emailService.sendEmailChangeConfirmation(user.getFullName(), email, token)));
        // The account's own inbox hears of it too, so the owner can stop it by changing the password.
        AfterCommit.send(() -> this.emailService.sendEmailChangeRequestedNotice(user.getFullName(), user.getEmail(), email));

        return EmailChangeStatus.SENT;
    }

    @Override
    public boolean isLinkValid(String token) {

        return this.findByLink(token).filter(user -> !isExpired(user)).isPresent();
    }

    private Optional<User> findByLink(String token) {

        return token == null || token.isBlank() || token.length() > 100
                ? Optional.empty()
                : this.userRepository.findByPendingEmailToken(SecretTokens.hash(token));
    }

    private static boolean isExpired(User user) {

        return user.getPendingEmailRequestedOn() == null
                || user.getPendingEmailRequestedOn().plus(LINK_VALIDITY).isBefore(LocalDateTime.now());
    }

    @Override
    @Transactional
    public EmailChangeStatus confirmChange(String token) {

        final Optional<User> found = this.findByLink(token);

        if (found.isEmpty()) {
            return EmailChangeStatus.LINK_INVALID;
        }

        final User user = found.get();
        final String oldEmail = user.getEmail();
        final String newEmail = user.getPendingEmail();
        final boolean expired = isExpired(user);
        final boolean taken = !expired && this.userRepository.findByEmailIgnoreCase(newEmail).isPresent();

        user.cancelPendingEmailChange();

        if (expired || taken) {
            this.userRepository.save(user);
            return expired ? EmailChangeStatus.LINK_INVALID : EmailChangeStatus.EMAIL_TAKEN;
        }

        user.setEmail(newEmail);
        // A "forgot password" link in the old inbox must not open the account any more.
        user.cancelPasswordReset();
        user.setModifiedOn(LocalDateTime.now());
        this.userRepository.save(user);

        this.userSignOut.everywhere(oldEmail);
        // Copies of emails to and from the old address: deleting the account later couldn't find them any more.
        this.emailRepository.moveWaitingMessages(oldEmail, newEmail);
        this.emailRepository.deleteAllFor(oldEmail);
        AfterCommit.send(() -> this.emailService.sendEmailChangedNotice(user.getFullName(), oldEmail, newEmail));

        LOGGER.info("User {} changed their email", user.getId());

        return EmailChangeStatus.CONFIRMED;
    }

}
