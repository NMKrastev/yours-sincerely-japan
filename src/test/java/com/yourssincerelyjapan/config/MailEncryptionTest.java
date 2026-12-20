package com.yourssincerelyjapan.config;

import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetupTest;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.io.IOException;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** With the site's own mail settings, a mail server that offers no encryption gets neither the password nor the email. */
class MailEncryptionTest {

    private static final String PREFIX = "spring.mail.properties.";

    @Test
    void nothingIsSentWithoutEncryption() throws IOException {
        // Not from the classpath: there the tests' own application.properties comes first.
        final Properties site = PropertiesLoaderUtils.loadProperties(
                new FileSystemResource("src/main/resources/application.properties"));

        final GreenMail server = new GreenMail(ServerSetupTest.SMTP.dynamicPort());
        server.start();
        try {
            server.setUser("site", "password");
            final JavaMailSenderImpl sender = new JavaMailSenderImpl();
            sender.setHost("127.0.0.1");
            sender.setPort(server.getSmtp().getPort());
            sender.setUsername("site");
            sender.setPassword("password");
            site.stringPropertyNames().stream().filter(name -> name.startsWith(PREFIX)).forEach(name ->
                    sender.getJavaMailProperties().setProperty(name.substring(PREFIX.length()), site.getProperty(name)));

            final SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom("site@test.bg");
            message.setTo("member@test.bg");
            message.setText("A secret link");

            assertThatThrownBy(() -> sender.send(message)).isInstanceOf(MailException.class)
                    .hasStackTraceContaining("STARTTLS is required");
            assertThat(server.getReceivedMessages()).isEmpty();

            // The encryption is what was missing: without the rule, this server takes the email.
            sender.getJavaMailProperties().setProperty("mail.smtp.starttls.required", "false");
            sender.send(message);
            assertThat(server.getReceivedMessages()).hasSize(1);
        } finally {
            server.stop();
        }
    }
}
