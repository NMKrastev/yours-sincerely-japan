package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.config.MailSenderConfiguration;
import com.yourssincerelyjapan.model.dto.ContactDTO;
import com.yourssincerelyjapan.model.entity.Email;
import com.yourssincerelyjapan.repository.EmailRepository;
import com.yourssincerelyjapan.service.ContactMessageService;
import com.yourssincerelyjapan.service.EmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

import static com.yourssincerelyjapan.constant.EmailConstant.MESSAGE_FROM;

/**
 * Messages from the contact form. Each is saved first and emailed to the site's inbox after that, so a day when no
 * email goes out only delays it.
 */
@Service
public class ContactMessageServiceImpl implements ContactMessageService {

    /** Younger ones may still be on their way. */
    static final Duration FIRST_TRY = Duration.ofMinutes(10);
    /** After that, trying again doesn't help. The message stays in the database as long as the other copies. */
    static final Duration KEEP_TRYING = Duration.ofDays(7);

    private static final Logger LOGGER = LoggerFactory.getLogger(ContactMessageServiceImpl.class);

    private final EmailRepository emailRepository;
    private final EmailService emailService;
    private final MailSenderConfiguration mailSenderConfiguration;

    public ContactMessageServiceImpl(EmailRepository emailRepository, EmailService emailService,
                                     MailSenderConfiguration mailSenderConfiguration) {
        this.emailRepository = emailRepository;
        this.emailService = emailService;
        this.mailSenderConfiguration = mailSenderConfiguration;
    }

    @Override
    public void receive(ContactDTO contactDTO) {

        final Email message = this.emailRepository.save(Email
                .builder()
                .emailFrom(contactDTO.getEmail())
                .emailTo(this.mailSenderConfiguration.getContactInbox())
                .emailSubject(String.format(MESSAGE_FROM, contactDTO.getFullName()))
                .emailContent(contactDTO.getContactContent())
                .receivedOn(LocalDateTime.now())
                .received(true)
                .waiting(true)
                .build());
        this.passOn(message, contactDTO.getFullName(), false);
    }

    @Scheduled(initialDelay = 15, fixedDelay = 30, timeUnit = TimeUnit.MINUTES)
    public void tryAgain() {

        final LocalDateTime now = LocalDateTime.now();
        this.emailRepository
                .findTop20ByWaitingTrueAndReceivedOnBetweenOrderByIdDesc(now.minus(KEEP_TRYING), now.minus(FIRST_TRY))
                .forEach(message -> this.passOn(message,
                        message.getEmailSubject().substring(String.format(MESSAGE_FROM, "").length()), true));
    }

    /** One line a day for the morning check (deploy/check.sh), until a day after the last try. */
    @Scheduled(cron = "0 0 5 * * *")
    public void reportWaiting() {

        final LocalDateTime now = LocalDateTime.now();
        final long waiting = this.emailRepository.countByWaitingTrueAndReceivedOnBetween(
                now.minus(KEEP_TRYING).minusDays(1), now.minusDays(1));
        if (waiting > 0) {
            LOGGER.error("{} contact message(s) couldn't be emailed for more than a day. They are tried again for {} days "
                    + "and stay in the table emails (waiting = 1)", waiting, KEEP_TRYING.toDays());
        }
    }

    private void passOn(Email message, String name, boolean again) {

        try {
            this.emailService.sendContactMessage(message, name, again);
        } catch (TaskRejectedException e) {
            // The site is stopping: it goes out after the start.
            LOGGER.warn("Contact message {} has to wait", message.getId());
        }
    }
}
