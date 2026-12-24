package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.entity.Email;
import com.yourssincerelyjapan.repository.EmailRepository;
import com.yourssincerelyjapan.service.EmailService;
import com.yourssincerelyjapan.service.ReCaptchaService;
import com.yourssincerelyjapan.service.impl.ContactMessageServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

/** What somebody wrote in the contact form is never lost, also when no email goes out. */
@SpringBootTest
@AutoConfigureMockMvc
class ContactMessageFlowTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private EmailRepository emailRepository;
    @Autowired private TransactionTemplate transaction;
    @Autowired private ContactMessageServiceImpl contactMessages;
    @MockitoBean private EmailService emailService;
    @MockitoBean private ReCaptchaService reCaptchaService;

    private final String visitor = "visitor-" + UUID.randomUUID() + "@test.bg";

    @AfterEach
    void cleanUp() {
        this.emailRepository.deleteAll(saved());
    }

    @Test
    void aMessageIsSavedBeforeItIsSentAndTriedAgainUntilItArrives() throws Exception {

        when(this.reCaptchaService.isHuman("person", ReCaptchaService.CONTACT_ACTION)).thenReturn(true);
        // Another thread, as the real one: it must find the message in the database already.
        final AtomicInteger savedWhenSent = new AtomicInteger();
        doAnswer(call -> {
            final Thread sender = new Thread(() -> savedWhenSent.set(saved().size()));
            sender.start();
            sender.join();
            return null;
        }).when(this.emailService).sendContactMessage(any(), any(), anyBoolean());
        this.mockMvc.perform(post("/contacts").param("fullName", "Hanako: Tanaka").param("email", this.visitor)
                        .param("contactContent", "Hello from Nara").param("g-recaptcha-response", "person").with(csrf())
                        .with(request -> {
                            request.setRemoteAddr("203.0.113.77");
                            return request;
                        }))
                .andExpect(redirectedUrl("/contacts?emailSent=true"));

        final ArgumentCaptor<Email> sent = ArgumentCaptor.forClass(Email.class);
        verify(this.emailService).sendContactMessage(sent.capture(), eq("Hanako: Tanaka"), eq(false));
        assertThat(savedWhenSent).hasValue(1);
        assertThat(saved()).singleElement().satisfies(message -> {
            assertThat(message.getId()).isEqualTo(sent.getValue().getId());
            assertThat(message.getEmailContent()).isEqualTo("Hello from Nara");
            assertThat(message.isWaiting()).isTrue();
        });

        // Just sent: it may still be on its way.
        clearInvocations(this.emailService);
        this.contactMessages.tryAgain();
        verifyNoInteractions(this.emailService);

        this.received(LocalDateTime.now().minusMinutes(11));
        this.contactMessages.tryAgain();
        verify(this.emailService).sendContactMessage(any(), eq("Hanako: Tanaka"), eq(true));

        clearInvocations(this.emailService);
        this.emailRepository.markPassedOn(saved().getFirst().getId());
        this.contactMessages.tryAgain();
        verifyNoInteractions(this.emailService);
    }

    @Test
    void afterAWeekItIsNotTriedAgainButStaysSaved() {

        this.emailRepository.save(Email.builder().emailFrom(this.visitor).emailTo("inbox@test.bg")
                .emailSubject("Message from: Old").emailContent("Old").received(true).waiting(true)
                .receivedOn(LocalDateTime.now().minusDays(8)).build());

        this.contactMessages.tryAgain();

        verifyNoInteractions(this.emailService);
        assertThat(saved()).hasSize(1);
    }

    @Test
    void aWaitingMessageMovesWithItsWritersNewAddress() {

        this.waiting(this.visitor);
        final String newAddress = "new-" + this.visitor;

        this.transaction.executeWithoutResult(status -> {
            this.emailRepository.moveWaitingMessages(this.visitor.toUpperCase(), newAddress);
            this.emailRepository.deleteAllFor(this.visitor);
        });

        assertThat(saved()).isEmpty();
        assertThat(this.emailRepository.findAllFor(newAddress)).singleElement().satisfies(m -> assertThat(m.isWaiting()).isTrue());
        this.transaction.executeWithoutResult(status -> this.emailRepository.deleteAllFor(newAddress));
        assertThat(this.emailRepository.findAllFor(newAddress)).isEmpty();
    }

    /** An account with the inbox's own address must not take other people's messages with it. */
    @Test
    void deletingTheCopiesOfTheInboxLeavesMessagesFromOthers() {

        this.waiting(this.visitor);

        this.transaction.executeWithoutResult(status -> this.emailRepository.deleteAllFor("inbox@test.bg"));

        assertThat(saved()).hasSize(1);
    }

    private void waiting(String from) {
        this.emailRepository.save(Email.builder().emailFrom(from).emailTo("inbox@test.bg")
                .emailSubject("Message from: Waiting").emailContent("Waiting").received(true).waiting(true)
                .receivedOn(LocalDateTime.now()).build());
    }

    private void received(LocalDateTime when) {
        final Email message = saved().getFirst();
        message.setReceivedOn(when);
        this.emailRepository.save(message);
    }

    private List<Email> saved() {
        return this.emailRepository.findAllFor(this.visitor);
    }
}
