package com.yourssincerelyjapan.service.impl;

import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.yourssincerelyjapan.config.MailSenderConfiguration;
import com.yourssincerelyjapan.config.SiteConfiguration;
import com.yourssincerelyjapan.model.entity.Email;
import com.yourssincerelyjapan.repository.EmailRepository;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/**
 * Sends real emails to an in-memory SMTP server and checks what a mail app would receive.
 */
class EmailServiceImplTest {

    private GreenMail greenMail;
    private EmailRepository emailRepository;
    private EmailServiceImpl emailService;

    @BeforeEach
    void setUp() {
        greenMail = new GreenMail(ServerSetupTest.SMTP.dynamicPort());
        greenMail.start();

        JavaMailSenderImpl mailSender = new JavaMailSenderImpl();
        mailSender.setHost("127.0.0.1");
        mailSender.setPort(greenMail.getSmtp().getPort());

        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        SpringTemplateEngine templateEngine = new SpringTemplateEngine();
        templateEngine.setTemplateResolver(resolver);

        MailSenderConfiguration mailConfig = new MailSenderConfiguration();
        mailConfig.setFrom("noreply@yourssincerelyjapan.com");
        mailConfig.setContactInbox("hello@yourssincerelyjapan.com");

        SiteConfiguration site = new SiteConfiguration();
        site.setBaseUrl("https://yourssincerelyjapan.com/");

        emailRepository = mock(EmailRepository.class);
        emailService = new EmailServiceImpl(emailRepository, mailConfig, mailSender, templateEngine, site);
    }

    @AfterEach
    void tearDown() {
        greenMail.stop();
    }

    private static List<Part> leafParts(Part part) throws Exception {
        List<Part> parts = new ArrayList<>();
        if (part.getContent() instanceof Multipart multipart) {
            for (int i = 0; i < multipart.getCount(); i++) {
                parts.addAll(leafParts(multipart.getBodyPart(i)));
            }
        } else {
            parts.add(part);
        }
        return parts;
    }

    private static String partOfType(MimeMessage message, String type) throws Exception {
        for (Part part : leafParts(message)) {
            if (part.isMimeType(type)) {
                return (String) part.getContent();
            }
        }
        return null;
    }

    @Test
    void confirmationEmailHasHtmlAndPlainTextWithTheLink() throws Exception {

        emailService.sendHtmlVerificationEmail("Hanako <Tanaka>", "hanako@example.com", "tok-123");

        MimeMessage[] received = greenMail.getReceivedMessages();
        assertThat(received).hasSize(1);
        MimeMessage message = received[0];

        assertThat(message.getSubject()).isEqualTo("Confirm your email address");
        InternetAddress from = (InternetAddress) message.getFrom()[0];
        assertThat(from.getAddress()).isEqualTo("noreply@yourssincerelyjapan.com");
        assertThat(from.getPersonal()).isEqualTo("Yours sincerely, Japan");
        assertThat(message.getHeader("X-Priority")).isNull();

        String link = "https://yourssincerelyjapan.com/users/account-verification?token=tok-123";

        String text = partOfType(message, "text/plain");
        assertThat(text).contains("Hi Hanako <Tanaka>,", link, "yourssincerelyjapan.com");

        String html = partOfType(message, "text/html");
        assertThat(html)
                .contains("href=\"" + link + "\"")
                .contains("Confirm email")
                .contains("href=\"https://yourssincerelyjapan.com/contacts\"")
                // The name is escaped, so it cannot inject markup.
                .contains("Hanako &lt;Tanaka&gt;")
                .doesNotContain("<Tanaka>");

        ArgumentCaptor<Email> saved = ArgumentCaptor.forClass(Email.class);
        verify(emailRepository).save(saved.capture());
        // The saved copy is the plain text without the secret link.
        assertThat(saved.getValue().getEmailContent())
                .isEqualTo(text.replace("\r\n", "\n").replace(link, "[link removed from the saved copy]"))
                .doesNotContain("tok-123");
        assertThat(saved.getValue().getEmailContent().length()).isLessThan(5000);
    }

    @Test
    void contactMessageComesFromTheSiteWithTheVisitorAsReplyTo() throws Exception {

        emailService.sendContactMessage(contactMessage(), "John Doe", false);

        MimeMessage message = greenMail.getReceivedMessages()[0];
        assertThat(((InternetAddress) message.getFrom()[0]).getAddress()).isEqualTo("noreply@yourssincerelyjapan.com");
        assertThat(((InternetAddress) message.getReplyTo()[0]).getAddress()).isEqualTo("john@example.com");
        assertThat(((InternetAddress) message.getAllRecipients()[0]).getAddress()).isEqualTo("hello@yourssincerelyjapan.com");
        assertThat(message.getSubject()).isEqualTo("Message from: John Doe");
        assertThat(GreenMailUtil.getBody(message)).contains("Hello!");
        verify(emailRepository).markPassedOn(7L);
    }

    @Test
    void aContactMessageThatCouldNotBeSentKeepsWaiting() {

        greenMail.stop();

        emailService.sendContactMessage(contactMessage(), "John Doe", false);

        verifyNoInteractions(emailRepository);
    }

    /** The mail server took it and only the goodbye failed: sending it again would make two. */
    @Test
    void aContactMessageTheServerTookIsNotSentTwice() {

        final var mailSender = mock(org.springframework.mail.javamail.JavaMailSender.class);
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage((jakarta.mail.Session) null));
        org.springframework.test.util.ReflectionTestUtils.setField(emailService, "javaMailSender", mailSender);
        doThrow(new org.springframework.mail.MailSendException("Failed to close server connection after message sending"))
                .when(mailSender).send(any(MimeMessage.class));

        emailService.sendContactMessage(contactMessage(), "John Doe", false);

        verify(emailRepository).markPassedOn(7L);
    }

    private static Email contactMessage() {

        final Email message = Email.builder().emailFrom("john@example.com").emailTo("an-older-inbox@example.com")
                .emailSubject("Message from: John Doe").emailContent("Hello!").received(true).waiting(true).build();
        org.springframework.test.util.ReflectionTestUtils.setField(message, "id", 7L);
        return message;
    }

    @Test
    void failedSendIsLoggedAndNotRecorded() {

        greenMail.stop();

        emailService.sendHtmlVerificationEmail("Ana", "ana@example.com", "t");

        verifyNoInteractions(emailRepository);
    }

    @Test
    void emailChangeConfirmationGoesToTheNewAddressWithItsLink() throws Exception {

        emailService.sendEmailChangeConfirmation("Ana", "new@example.com", "tok-9");

        // Nobody has confirmed the address, so no copy is kept for it.
        org.mockito.Mockito.verifyNoInteractions(emailRepository);
        MimeMessage message = greenMail.getReceivedMessages()[0];
        assertThat(message.getSubject()).isEqualTo("Confirm your new email address");
        assertThat(((InternetAddress) message.getAllRecipients()[0]).getAddress()).isEqualTo("new@example.com");
        assertThat(partOfType(message, "text/plain"))
                .contains("https://yourssincerelyjapan.com/users/profile/email/confirm?token=tok-9", "24 hours");
    }

    @Test
    void aReportNoticeKeepsNoCopyOfTheReportedWords() throws Exception {

        emailService.sendReportNotice("the dream \"To see snow\"", "Spam");

        org.mockito.Mockito.verifyNoInteractions(emailRepository);
        assertThat(partOfType(greenMail.getReceivedMessages()[0], "text/plain")).contains("To see snow", "Spam");
    }

    @Test
    void emailChangedNoticeGoesToTheOldAddress() throws Exception {

        emailService.sendEmailChangedNotice("Ana", "old@example.com", "new@example.com");

        // Copies for the old address go with the change, so none is made now.
        org.mockito.Mockito.verifyNoInteractions(emailRepository);
        MimeMessage message = greenMail.getReceivedMessages()[0];
        assertThat(message.getSubject()).isEqualTo("Your email address was changed");
        assertThat(((InternetAddress) message.getAllRecipients()[0]).getAddress()).isEqualTo("old@example.com");
        assertThat(partOfType(message, "text/plain"))
                .contains("new@example.com", "https://yourssincerelyjapan.com/contacts");
    }

    @Test
    void emailChangeRequestNoticeGoesToTheCurrentAddress() throws Exception {

        emailService.sendEmailChangeRequestedNotice("Ana", "current@example.com", "new@example.com");

        MimeMessage message = greenMail.getReceivedMessages()[0];
        assertThat(message.getSubject()).isEqualTo("Someone asked to change your email address");
        assertThat(((InternetAddress) message.getAllRecipients()[0]).getAddress()).isEqualTo("current@example.com");
        assertThat(partOfType(message, "text/plain"))
                .contains("new@example.com", "change your password now",
                        "https://yourssincerelyjapan.com/users/password/forgot");
    }

    @Test
    void accountExistsNoticeOffersANewPasswordAndHoldsNoSecret() throws Exception {
        emailService.sendAccountExistsNotice("Ana", "ana@example.com");

        ArgumentCaptor<Email> saved = ArgumentCaptor.forClass(Email.class);
        verify(emailRepository).save(saved.capture());
        assertThat(saved.getValue().getEmailTo()).isEqualTo("ana@example.com");
        assertThat(saved.getValue().getEmailSubject()).isEqualTo("You already have an account");
        assertThat(saved.getValue().getEmailContent()).contains("nothing was changed", "Choose a new password");
    }

    @Test
    void passwordChangedNoticeHasAContactLink() throws Exception {

        emailService.sendPasswordChangedNotice("Ana", "ana@example.com");

        MimeMessage message = greenMail.getReceivedMessages()[0];
        assertThat(message.getSubject()).isEqualTo("Your password was changed");
        assertThat(partOfType(message, "text/plain")).contains("https://yourssincerelyjapan.com/contacts");
    }

    @Test
    void passwordResetEmailHasTheLinkButTheSavedCopyDoesNot() throws Exception {

        emailService.sendPasswordResetLink("Ana", "ana@example.com", "secret-abc");

        MimeMessage message = greenMail.getReceivedMessages()[0];
        assertThat(message.getSubject()).isEqualTo("Reset your password");
        assertThat(partOfType(message, "text/plain"))
                .contains("https://yourssincerelyjapan.com/users/password/reset?token=secret-abc");
        assertThat(partOfType(message, "text/html"))
                .contains("href=\"https://yourssincerelyjapan.com/users/password/reset?token=secret-abc\"");

        ArgumentCaptor<Email> saved = ArgumentCaptor.forClass(Email.class);
        verify(emailRepository).save(saved.capture());
        assertThat(saved.getValue().getEmailContent()).doesNotContain("secret-abc").contains("[link removed");
    }

    @Test
    void accountDeletedNoticeSaysGoodbyeWithoutAButton() throws Exception {

        emailService.sendAccountDeletedNotice("Ana", "ana@example.com");

        // The account is gone, so no copy is kept.
        org.mockito.Mockito.verifyNoInteractions(emailRepository);
        MimeMessage message = greenMail.getReceivedMessages()[0];
        assertThat(message.getSubject()).isEqualTo("Your account was deleted");
        assertThat(partOfType(message, "text/plain"))
                .contains("Hi Ana,", "has been deleted", "always welcome back", "last email");
    }

    @Test
    void theCommentNoticeCanBeSwitchedOffAndIsNotKept() throws Exception {

        emailService.sendCommentNotice("Hanako", "hanako@example.com", "Snow <in> Nikko", 7L, true);

        MimeMessage message = greenMail.getReceivedMessages()[0];
        assertThat(message.getSubject()).isEqualTo("A new comment on your story");
        String off = "https://yourssincerelyjapan.com/users/profile#emails";
        assertThat(partOfType(message, "text/plain")).contains("Snow <in> Nikko", "https://yourssincerelyjapan.com/comments/7",
                "Switch these emails off under Emails in your account settings: " + off);
        assertThat(partOfType(message, "text/html")).contains("Snow &lt;in&gt; Nikko", "href=\"" + off + "\"");
        verifyNoInteractions(emailRepository);
    }

    @Test
    void emailsAboutTheAccountHaveNoSwitch() throws Exception {

        emailService.sendPasswordChangedNotice("Hanako", "hanako@example.com");

        assertThat(partOfType(greenMail.getReceivedMessages()[0], "text/html")).doesNotContain("Switch these emails off");
        assertThat(partOfType(greenMail.getReceivedMessages()[0], "text/plain")).doesNotContain("Switch these emails off");
    }
}
