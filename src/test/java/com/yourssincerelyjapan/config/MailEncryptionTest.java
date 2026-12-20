package com.yourssincerelyjapan.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** With the site's own mail settings, a mail server that offers no encryption gets neither the password nor the email. */
class MailEncryptionTest {

    private static final String PREFIX = "spring.mail.properties.";

    private final List<String> received = new CopyOnWriteArrayList<>();
    private ServerSocket server;

    @BeforeEach
    void startAMailServerWithoutEncryption() throws IOException {
        this.server = new ServerSocket(0, 5, InetAddress.getLoopbackAddress());
        Thread.ofVirtual().start(() -> {
            while (!this.server.isClosed()) {
                try (Socket client = this.server.accept()) {
                    answer(client);
                } catch (IOException e) {
                    // The test is over, or the client left.
                }
            }
        });
    }

    @AfterEach
    void stop() throws IOException {
        this.server.close();
    }

    @Test
    void nothingIsSentWithoutEncryption() throws IOException {
        final JavaMailSenderImpl sender = siteMailSender();

        assertThatThrownBy(() -> sender.send(message())).isInstanceOf(MailException.class)
                .hasStackTraceContaining("STARTTLS is required");
        assertThat(this.received).noneMatch(line -> line.startsWith("AUTH") || line.startsWith("MAIL")
                || line.contains("A secret link"));
    }

    /** The server above does take emails, so the rule is what stops them. */
    @Test
    void withoutTheRuleTheServerGetsTheEmail() throws IOException {
        final JavaMailSenderImpl sender = siteMailSender();
        sender.getJavaMailProperties().setProperty("mail.smtp.starttls.required", "false");

        sender.send(message());

        assertThat(this.received).anyMatch(line -> line.startsWith("AUTH")).contains("A secret link");
    }

    private JavaMailSenderImpl siteMailSender() throws IOException {
        // Not from the classpath: there the tests' own application.properties comes first.
        final Properties site = PropertiesLoaderUtils.loadProperties(
                new FileSystemResource("src/main/resources/application.properties"));
        final JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost("127.0.0.1");
        sender.setPort(this.server.getLocalPort());
        sender.setUsername("site");
        sender.setPassword("password");
        site.stringPropertyNames().stream().filter(name -> name.startsWith(PREFIX)).forEach(name ->
                sender.getJavaMailProperties().setProperty(name.substring(PREFIX.length()), site.getProperty(name)));
        return sender;
    }

    private static SimpleMailMessage message() {
        final SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom("site@test.bg");
        message.setTo("member@test.bg");
        message.setText("A secret link");
        return message;
    }

    private void answer(Socket client) throws IOException {
        final BufferedReader in = new BufferedReader(new InputStreamReader(client.getInputStream(), StandardCharsets.US_ASCII));
        final PrintWriter out = new PrintWriter(client.getOutputStream(), true, StandardCharsets.US_ASCII);
        out.print("220 test\r\n");
        out.flush();
        boolean text = false;
        for (String line = in.readLine(); line != null; line = in.readLine()) {
            this.received.add(line);
            if (text && !line.equals(".")) {
                continue;
            }
            final String reply;
            if (line.startsWith("EHLO")) {
                reply = "250-test\r\n250 AUTH PLAIN";
            } else if (line.startsWith("AUTH")) {
                reply = "235 ok";
            } else if (line.equals("DATA")) {
                reply = "354 go on";
            } else {
                reply = line.equals("QUIT") ? "221 bye" : "250 ok";
            }
            text = line.equals("DATA");
            out.print(reply + "\r\n");
            out.flush();
        }
    }
}
