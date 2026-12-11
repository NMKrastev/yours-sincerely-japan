package com.yourssincerelyjapan.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Who the site's emails come from and where contact-form messages go. Kept apart from the SMTP login,
 * which for email services such as Brevo is not an email address.
 */
@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "yours.sincerely.japan.mail")
public class MailSenderConfiguration {

    /** Address the site's emails are sent from, e.g. noreply@yourssincerelyjapan.com. */
    private String from;

    /** Display name shown next to the sender address. */
    private String fromName = "Yours sincerely, Japan";

    /** Inbox that receives contact-form messages. */
    private String contactInbox;
}
