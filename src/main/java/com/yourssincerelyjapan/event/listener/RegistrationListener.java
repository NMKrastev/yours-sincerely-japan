package com.yourssincerelyjapan.event.listener;

import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.entity.UserAccountConfirmation;
import com.yourssincerelyjapan.event.OnRegistrationCompleteEvent;
import com.yourssincerelyjapan.service.UserAccountConfirmationService;
import com.yourssincerelyjapan.service.EmailService;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;


@Component
public class RegistrationListener {

    private final UserAccountConfirmationService confirmationService;
    private final EmailService emailService;

    public RegistrationListener(UserAccountConfirmationService confirmationService, EmailService emailService) {

        this.confirmationService = confirmationService;
        this.emailService = emailService;
    }

    @EventListener
    public void onApplicationEvent(OnRegistrationCompleteEvent event) {

        final User user = event.getUser();

        final UserAccountConfirmation confirmation = new UserAccountConfirmation(user);

        this.confirmationService.saveVerificationToken(confirmation);

        // Once the account is really saved: otherwise the link in the email could lead nowhere.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                emailService.sendHtmlVerificationEmail(user.getFullName(), user.getEmail(), confirmation.getToken());
            }
        });
    }
}
