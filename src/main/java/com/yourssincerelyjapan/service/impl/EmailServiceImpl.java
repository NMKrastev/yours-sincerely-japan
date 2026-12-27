package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.config.MailSenderConfiguration;
import com.yourssincerelyjapan.config.SiteConfiguration;
import com.yourssincerelyjapan.model.email.EmailMessage;
import com.yourssincerelyjapan.model.entity.Email;
import com.yourssincerelyjapan.repository.EmailRepository;
import com.yourssincerelyjapan.service.EmailService;
import com.yourssincerelyjapan.utils.EmailUtils;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.io.UnsupportedEncodingException;
import java.time.LocalDateTime;
import java.util.List;

import static com.yourssincerelyjapan.constant.EmailConstant.*;

@Service
@Configuration
@EnableAsync
public class EmailServiceImpl implements EmailService {

    private static final Logger LOGGER = LoggerFactory.getLogger(EmailServiceImpl.class);

    private final EmailRepository emailRepository;
    private final MailSenderConfiguration mailSenderConfiguration;
    private final JavaMailSender javaMailSender;
    private final TemplateEngine templateEngine;
    private final SiteConfiguration siteConfiguration;

    public EmailServiceImpl(EmailRepository emailRepository, MailSenderConfiguration mailSenderConfiguration,
                            JavaMailSender javaMailSender, TemplateEngine templateEngine,
                            SiteConfiguration siteConfiguration) {

        this.emailRepository = emailRepository;
        this.mailSenderConfiguration = mailSenderConfiguration;
        this.javaMailSender = javaMailSender;
        this.templateEngine = templateEngine;
        this.siteConfiguration = siteConfiguration;
    }

    /**
     * Contact-form message to the site's inbox. It is sent from the site's own address with the
     * visitor as Reply-To: sending "from" the visitor's address would fail the sender checks
     * (SPF/DKIM/DMARC) that keep mail out of spam.
     */
    @Override
    @Async
    public void sendContactMessage(Email message, String name, boolean again) {

        try {

            final MimeMessage mimeMessage = this.javaMailSender.createMimeMessage();
            final MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, false, EMAIL_ENCODING);

            helper.setFrom(this.fromAddress());
            // Not the address saved with it: that may have been wrong, and be the reason why it waits.
            helper.setTo(this.mailSenderConfiguration.getContactInbox());
            helper.setReplyTo(new InternetAddress(message.getEmailFrom(), name, EMAIL_ENCODING));
            helper.setSubject(message.getEmailSubject());
            helper.setText(message.getEmailContent());

            this.sendOnce(mimeMessage);
            this.emailRepository.markPassedOn(message.getId());

        } catch (MessagingException | MailException | UnsupportedEncodingException e) {
            if (again) {
                LOGGER.warn("Contact message {} still can't be sent: {}", message.getId(), e.getMessage());
            } else {
                LOGGER.error("Could not send contact message {}. It is saved and will be tried again", message.getId(), e);
            }
        }
    }

    /** An error only while saying goodbye to the mail server isn't one: the message is on its way. */
    private void sendOnce(MimeMessage mimeMessage) {

        try {
            this.javaMailSender.send(mimeMessage);
        } catch (MailSendException e) {
            if (!e.getFailedMessages().isEmpty()) {
                throw e;
            }
            LOGGER.warn("The mail server took a message but then: {}", e.getMessage());
        }
    }

    @Override
    @Async
    public void sendHtmlVerificationEmail(String name, String emailTo, String token) {

        final String baseUrl = this.siteConfiguration.getBaseUrl();
        final String siteName = this.mailSenderConfiguration.getFromName();

        final EmailMessage message = new EmailMessage(
                SUBJECT_CONFIRM_EMAIL,
                PREHEADER_CONFIRM_EMAIL,
                name,
                List.of(String.format(TEXT_WELCOME, siteName), TEXT_CONFIRM_EMAIL),
                BUTTON_CONFIRM_EMAIL,
                EmailUtils.getVerificationUrl(baseUrl, token),
                String.format(FOOTER_SIGN_UP, EmailUtils.siteHost(baseUrl)));

        this.send(emailTo, message);
    }

    @Override
    @Async
    public void sendEmailChangeConfirmation(String name, String newEmail, String token) {

        final String baseUrl = this.siteConfiguration.getBaseUrl();

        // No copy: the address isn't theirs until they confirm it, so deleting the account couldn't find the copy.
        this.send(newEmail, new EmailMessage(
                SUBJECT_CONFIRM_NEW_EMAIL,
                PREHEADER_CONFIRM_NEW_EMAIL,
                name,
                List.of(String.format(TEXT_CONFIRM_NEW_EMAIL, this.mailSenderConfiguration.getFromName()),
                        TEXT_CONFIRM_NEW_EMAIL_HOW),
                BUTTON_CONFIRM_NEW_EMAIL,
                EmailUtils.getEmailChangeUrl(baseUrl, token),
                String.format(FOOTER_EMAIL_CHANGE, EmailUtils.siteHost(baseUrl))), false);
    }

    @Override
    @Async
    public void sendEmailChangedNotice(String name, String oldEmail, String newEmail) {

        final String baseUrl = this.siteConfiguration.getBaseUrl();

        // No copy: the copies of emails to the old address are deleted with the change (EmailChangeServiceImpl).
        this.send(oldEmail, new EmailMessage(
                SUBJECT_EMAIL_CHANGED,
                PREHEADER_EMAIL_CHANGED,
                name,
                List.of(String.format(TEXT_EMAIL_CHANGED, this.mailSenderConfiguration.getFromName(), newEmail),
                        TEXT_EMAIL_CHANGED_NOT_YOU),
                BUTTON_CONTACT_US,
                EmailUtils.siteUrl(baseUrl) + "/contacts",
                String.format(FOOTER_EMAIL_CHANGED, EmailUtils.siteHost(baseUrl))), false);
    }

    @Override
    @Async
    public void sendEmailChangeRequestedNotice(String name, String currentEmail, String newEmail) {

        final String baseUrl = this.siteConfiguration.getBaseUrl();

        this.send(currentEmail, new EmailMessage(
                SUBJECT_EMAIL_CHANGE_REQUESTED,
                PREHEADER_EMAIL_CHANGE_REQUESTED,
                name,
                List.of(String.format(TEXT_EMAIL_CHANGE_REQUESTED, this.mailSenderConfiguration.getFromName(), newEmail),
                        TEXT_EMAIL_CHANGE_REQUESTED_NOT_YOU),
                BUTTON_CHANGE_PASSWORD,
                EmailUtils.siteUrl(baseUrl) + "/users/password/forgot",
                String.format(FOOTER_EMAIL_CHANGED, EmailUtils.siteHost(baseUrl))));
    }

    @Override
    @Async
    public void sendAccountExistsNotice(String name, String email) {

        final String baseUrl = this.siteConfiguration.getBaseUrl();

        this.send(email, new EmailMessage(
                SUBJECT_ACCOUNT_EXISTS,
                PREHEADER_ACCOUNT_EXISTS,
                name,
                List.of(String.format(TEXT_ACCOUNT_EXISTS, this.mailSenderConfiguration.getFromName()),
                        TEXT_ACCOUNT_EXISTS_HOW),
                BUTTON_CHOOSE_PASSWORD,
                EmailUtils.siteUrl(baseUrl) + "/users/password/forgot",
                String.format(FOOTER_ACCOUNT_EXISTS, EmailUtils.siteHost(baseUrl))));
    }

    @Override
    @Async
    public void sendPasswordResetLink(String name, String email, String token) {

        final String baseUrl = this.siteConfiguration.getBaseUrl();

        this.send(email, new EmailMessage(
                SUBJECT_PASSWORD_RESET,
                PREHEADER_PASSWORD_RESET,
                name,
                List.of(String.format(TEXT_PASSWORD_RESET, this.mailSenderConfiguration.getFromName()),
                        TEXT_PASSWORD_RESET_HOW),
                BUTTON_PASSWORD_RESET,
                EmailUtils.getPasswordResetUrl(baseUrl, token),
                String.format(FOOTER_PASSWORD_RESET, EmailUtils.siteHost(baseUrl))));
    }

    @Override
    @Async
    public void sendAccountDeletedNotice(String name, String email) {

        final String baseUrl = this.siteConfiguration.getBaseUrl();

        // No copy: the account and everything about it is already gone.
        this.send(email, new EmailMessage(
                SUBJECT_ACCOUNT_DELETED,
                PREHEADER_ACCOUNT_DELETED,
                name,
                List.of(String.format(TEXT_ACCOUNT_DELETED, this.mailSenderConfiguration.getFromName()),
                        TEXT_ACCOUNT_DELETED_COME_BACK),
                null,
                null,
                String.format(FOOTER_ACCOUNT_DELETED, EmailUtils.siteHost(baseUrl))), false);
    }

    @Override
    @Async
    public void sendPasswordChangedNotice(String name, String email) {

        final String baseUrl = this.siteConfiguration.getBaseUrl();

        this.send(email, new EmailMessage(
                SUBJECT_PASSWORD_CHANGED,
                PREHEADER_PASSWORD_CHANGED,
                name,
                List.of(String.format(TEXT_PASSWORD_CHANGED, this.mailSenderConfiguration.getFromName()),
                        TEXT_PASSWORD_CHANGED_NOT_YOU),
                BUTTON_CONTACT_US,
                EmailUtils.siteUrl(baseUrl) + "/contacts",
                String.format(FOOTER_PASSWORD_CHANGED, EmailUtils.siteHost(baseUrl))));
    }

    @Override
    @Async
    public void sendReportNotice(String what, String reason) {

        final String baseUrl = this.siteConfiguration.getBaseUrl();

        // No copy: it may hold words of the reported dream, and deleting its writer's account couldn't find it.
        this.send(this.mailSenderConfiguration.getContactInbox(), new EmailMessage(
                SUBJECT_REPORT,
                PREHEADER_REPORT,
                "there",
                List.of(String.format(TEXT_REPORT, what), String.format(TEXT_REPORT_REASON, reason)),
                BUTTON_REPORT,
                EmailUtils.siteUrl(baseUrl) + "/admin/reports",
                String.format(FOOTER_REPORT, EmailUtils.siteHost(baseUrl))), false);
    }

    @Override
    @Async
    public void sendRemovedNotice(String name, String email, String what, String reason) {

        final String baseUrl = this.siteConfiguration.getBaseUrl();

        this.send(email, new EmailMessage(
                SUBJECT_REMOVED,
                PREHEADER_REMOVED,
                name,
                List.of(String.format(TEXT_REMOVED, what, reason), TEXT_REMOVED_MISTAKE),
                BUTTON_HOUSE_RULES,
                EmailUtils.siteUrl(baseUrl) + "/house-rules",
                String.format(FOOTER_REMOVED, EmailUtils.siteHost(baseUrl))));
    }

    @Override
    @Async
    public void sendBlockedNotice(String name, String email, String reason, boolean postsHidden) {

        final String baseUrl = this.siteConfiguration.getBaseUrl();

        this.send(email, new EmailMessage(
                SUBJECT_BLOCKED,
                PREHEADER_BLOCKED,
                name,
                List.of(String.format(TEXT_BLOCKED, this.mailSenderConfiguration.getFromName(), reason),
                        postsHidden ? TEXT_BLOCKED_POSTS_HIDDEN : TEXT_BLOCKED_POSTS_VISIBLE,
                        TEXT_BLOCKED_MISTAKE),
                BUTTON_HOUSE_RULES,
                EmailUtils.siteUrl(baseUrl) + "/house-rules",
                String.format(FOOTER_REMOVED, EmailUtils.siteHost(baseUrl))));
    }

    @Override
    @Async
    public void sendUnblockedNotice(String name, String email) {

        final String baseUrl = this.siteConfiguration.getBaseUrl();

        this.send(email, new EmailMessage(
                SUBJECT_UNBLOCKED,
                PREHEADER_UNBLOCKED,
                name,
                List.of(String.format(TEXT_UNBLOCKED, this.mailSenderConfiguration.getFromName()), TEXT_UNBLOCKED_RULES),
                BUTTON_SIGN_IN,
                EmailUtils.siteUrl(baseUrl) + "/users/login",
                String.format(FOOTER_REMOVED, EmailUtils.siteHost(baseUrl))));
    }

    @Override
    @Async
    public void sendCommentNotice(String name, String email, String storyTitle, Long commentId, boolean ownStory) {

        final String baseUrl = this.siteConfiguration.getBaseUrl();
        final String site = EmailUtils.siteUrl(baseUrl);

        // No copy: the title may be somebody else's, and deleting their account couldn't find it.
        this.send(email, new EmailMessage(
                ownStory ? SUBJECT_COMMENT : SUBJECT_REPLY,
                PREHEADER_COMMENT,
                name,
                List.of(String.format(ownStory ? TEXT_COMMENT : TEXT_REPLY, storyTitle), TEXT_COMMENT_HOW_OFTEN),
                BUTTON_COMMENT,
                site + "/comments/" + commentId,
                String.format(FOOTER_REMOVED, EmailUtils.siteHost(baseUrl)),
                site + "/users/profile#emails"), false);
    }

    /**
     * Sends a templated email as HTML with a plain-text alternative, and records it.
     */
    void send(String emailTo, EmailMessage message) {

        this.send(emailTo, message, true);
    }

    /**
     * Sends a templated email as HTML with a plain-text alternative, and records it if {@code keepCopy}.
     */
    void send(String emailTo, EmailMessage message, boolean keepCopy) {

        final String baseUrl = this.siteConfiguration.getBaseUrl();
        final String siteName = this.mailSenderConfiguration.getFromName();
        final String plainText = message.toPlainText(siteName, EmailUtils.siteUrl(baseUrl));

        try {

            final Context context = new Context();
            context.setVariable("message", message);
            context.setVariable("siteName", siteName);
            context.setVariable("siteUrl", EmailUtils.siteUrl(baseUrl));
            context.setVariable("siteHost", EmailUtils.siteHost(baseUrl));

            final String html = this.templateEngine.process(MESSAGE_TEMPLATE, context);

            final MimeMessage mimeMessage = this.javaMailSender.createMimeMessage();
            final MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, EMAIL_ENCODING);

            helper.setFrom(this.fromAddress());
            helper.setTo(emailTo);
            helper.setSubject(message.subject());
            helper.setText(plainText, html);

            this.javaMailSender.send(mimeMessage);

            if (!keepCopy) {
                return;
            }
            this.emailRepository.save(Email
                    .builder()
                    .emailFrom(this.mailSenderConfiguration.getFrom())
                    .emailTo(emailTo)
                    .emailSubject(message.subject())
                    // The saved copy never holds the button's link: for confirmation and password
                    // reset emails that link is a secret, and anyone with a copy of the database could use it.
                    .emailContent(message.hasButton()
                            ? plainText.replace(message.buttonUrl(), "[link removed from the saved copy]")
                            : plainText)
                    .createdOn(LocalDateTime.now())
                    .sent(true)
                    .build());

        } catch (MessagingException | MailException | UnsupportedEncodingException e) {
            LOGGER.error("Could not send \"{}\"", message.subject(), e);
        }
    }

    private InternetAddress fromAddress() throws UnsupportedEncodingException {

        return new InternetAddress(this.mailSenderConfiguration.getFrom(),
                this.mailSenderConfiguration.getFromName(), EMAIL_ENCODING);
    }
}
