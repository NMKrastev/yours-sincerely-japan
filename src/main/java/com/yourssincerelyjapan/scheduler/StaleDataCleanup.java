package com.yourssincerelyjapan.scheduler;

import com.yourssincerelyjapan.repository.ConfirmationRepository;
import com.yourssincerelyjapan.repository.RememberMeTokenRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.service.AccountDeletionService;
import com.yourssincerelyjapan.service.impl.EmailChangeServiceImpl;
import com.yourssincerelyjapan.service.impl.PasswordResetServiceImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Every night, deletes what no longer has a use, as the privacy policy says:
 * <ul>
 *     <li>sign-ups never confirmed within {@link #UNCONFIRMED_DAYS} days (the link works for 7);</li>
 *     <li>"Keep me signed in" records not used for {@link #REMEMBER_ME_DAYS} days (they work for 30);</li>
 *     <li>email change and password reset requests whose links have run out.</li>
 * </ul>
 */
@Component
public class StaleDataCleanup {

    private static final Logger LOGGER = LoggerFactory.getLogger(StaleDataCleanup.class);

    static final int UNCONFIRMED_DAYS = 30;
    static final int REMEMBER_ME_DAYS = 30;
    // As long as the links work.
    static final Duration EMAIL_CHANGE_LINK = EmailChangeServiceImpl.LINK_VALIDITY;
    static final Duration PASSWORD_RESET_LINK = PasswordResetServiceImpl.LINK_VALIDITY;

    private final ConfirmationRepository confirmationRepository;
    private final RememberMeTokenRepository rememberMeTokenRepository;
    private final UserRepository userRepository;
    private final AccountDeletionService accountDeletionService;
    private final TransactionTemplate transaction;

    public StaleDataCleanup(ConfirmationRepository confirmationRepository,
                            RememberMeTokenRepository rememberMeTokenRepository, UserRepository userRepository,
                            AccountDeletionService accountDeletionService, TransactionTemplate transaction) {

        this.confirmationRepository = confirmationRepository;
        this.rememberMeTokenRepository = rememberMeTokenRepository;
        this.userRepository = userRepository;
        this.accountDeletionService = accountDeletionService;
        this.transaction = transaction;
    }

    @Scheduled(cron = "0 50 4 * * *")
    public void run() {

        final LocalDateTime now = LocalDateTime.now();
        final int signUps = this.deleteUnconfirmedSignUps(now.minusDays(UNCONFIRMED_DAYS));
        final Integer others = this.transaction.execute(status -> {
            final int tokens = this.rememberMeTokenRepository.deleteUnusedSince(now.minusDays(REMEMBER_ME_DAYS));
            final int changes = this.userRepository.clearEmailChangesRequestedBefore(now.minus(EMAIL_CHANGE_LINK));
            final int resets = this.userRepository.clearPasswordResetsRequestedBefore(now.minus(PASSWORD_RESET_LINK));
            if (tokens + changes + resets > 0) {
                LOGGER.info("Cleared {} unused \"keep me signed in\" records, {} email change and {} password reset requests",
                        tokens, changes, resets);
            }
            return tokens + changes + resets;
        });
        if (signUps > 0) {
            LOGGER.info("Deleted {} sign-ups never confirmed within {} days", signUps, UNCONFIRMED_DAYS);
        }
    }

    /** One at a time, so one that fails doesn't keep the others. */
    int deleteUnconfirmedSignUps(LocalDateTime before) {

        int deleted = 0;
        for (Long userId : this.confirmationRepository.findUserIdsSentBefore(before)) {
            try {
                // Only a sign-up nobody ever touched: switched off, never changed (a password reset or an admin
                // would have), nothing posted, not blocked. Anything else keeps the account; only the old link goes.
                final boolean untouched = Boolean.TRUE.equals(this.transaction.execute(status -> {
                    final boolean neverUsed = this.userRepository.findById(userId)
                            .map(user -> !user.isEnabled() && user.getModifiedOn() == null && !user.isBlocked()
                                    && !this.userRepository.hasPosted(userId))
                            .orElse(false);
                    if (!neverUsed) {
                        this.confirmationRepository.deleteByUserId(userId);
                    }
                    return neverUsed;
                }));
                if (untouched) {
                    this.accountDeletionService.deleteAccount(userId);
                    deleted++;
                }
            } catch (RuntimeException e) {
                LOGGER.warn("Could not delete the unconfirmed sign-up {}", userId, e);
            }
        }
        return deleted;
    }
}
