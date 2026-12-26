package com.yourssincerelyjapan.event.listener;

import com.yourssincerelyjapan.event.OnRegistrationCompleteEvent;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.entity.UserAccountConfirmation;
import com.yourssincerelyjapan.service.EmailService;
import com.yourssincerelyjapan.service.UserAccountConfirmationService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class RegistrationListenerTest {

    private final UserAccountConfirmationService confirmationService = mock(UserAccountConfirmationService.class);
    private final EmailService emailService = mock(EmailService.class);
    private final RegistrationListener registrationListener = new RegistrationListener(this.confirmationService, this.emailService);

    @Test
    void aNewMemberGetsASavedLinkAndAnEmailWithThatSameLink() {

        final User user = new User();
        user.setFullName("John Doe");
        user.setEmail("john.doe@example.com");

        TransactionSynchronizationManager.initSynchronization();
        try {
            this.registrationListener.onApplicationEvent(new OnRegistrationCompleteEvent(user));
            // Not before the account is really saved.
            verifyNoInteractions(this.emailService);
            TransactionSynchronizationUtils.triggerAfterCommit();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        final ArgumentCaptor<UserAccountConfirmation> saved = ArgumentCaptor.forClass(UserAccountConfirmation.class);
        verify(this.confirmationService).saveVerificationToken(saved.capture());
        assertThat(saved.getValue().getUser()).isSameAs(user);
        assertThat(saved.getValue().getToken()).isEqualTo(com.yourssincerelyjapan.utils.SecretTokens.hash(saved.getValue().getSecret()));
        verify(this.emailService).sendHtmlVerificationEmail(eq("John Doe"), eq("john.doe@example.com"), eq(saved.getValue().getSecret()));
    }
}
