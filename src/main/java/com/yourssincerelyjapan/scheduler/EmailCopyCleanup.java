package com.yourssincerelyjapan.scheduler;

import com.yourssincerelyjapan.repository.EmailRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * The site keeps a copy of each email it sends and each contact message it receives. Copies older than
 * {@code yours.sincerely.japan.email-copies.keep-days} (90 by default) are deleted every night, as the
 * privacy policy says.
 */
@Component
public class EmailCopyCleanup {

    private static final Logger LOGGER = LoggerFactory.getLogger(EmailCopyCleanup.class);

    private final EmailRepository emailRepository;
    private final int keepDays;

    public EmailCopyCleanup(EmailRepository emailRepository,
                            @Value("${yours.sincerely.japan.email-copies.keep-days:90}") int keepDays) {
        this.emailRepository = emailRepository;
        this.keepDays = keepDays;
    }

    @Scheduled(cron = "0 30 4 * * *")
    @Transactional
    public int deleteOldCopies() {

        final int deleted = this.emailRepository.deleteOlderThan(LocalDateTime.now().minusDays(this.keepDays));
        if (deleted > 0) {
            LOGGER.info("Deleted {} saved email copies older than {} days", deleted, this.keepDays);
        }
        return deleted;
    }
}
