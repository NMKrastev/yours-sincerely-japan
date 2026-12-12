package com.yourssincerelyjapan.scheduler;

import com.yourssincerelyjapan.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/** Deletes notifications older than 90 days every night, as the privacy policy says. */
@Component
public class NotificationCleanup {

    private static final Logger LOGGER = LoggerFactory.getLogger(NotificationCleanup.class);
    private static final int KEEP_DAYS = 90;

    private final NotificationRepository notificationRepository;

    public NotificationCleanup(NotificationRepository notificationRepository) {

        this.notificationRepository = notificationRepository;
    }

    @Scheduled(cron = "0 40 4 * * *")
    @Transactional
    public int deleteOldNotifications() {

        final int deleted = this.notificationRepository.deleteOlderThan(LocalDateTime.now().minusDays(KEEP_DAYS));
        if (deleted > 0) {
            LOGGER.info("Deleted {} notifications older than {} days", deleted, KEEP_DAYS);
        }
        return deleted;
    }
}
