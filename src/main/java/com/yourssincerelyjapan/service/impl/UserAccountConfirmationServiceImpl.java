package com.yourssincerelyjapan.service.impl;

import java.time.LocalDateTime;
import java.time.Duration;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.entity.UserAccountConfirmation;
import com.yourssincerelyjapan.repository.ConfirmationRepository;
import com.yourssincerelyjapan.service.UserAccountConfirmationService;
import com.yourssincerelyjapan.service.UserService;
import com.yourssincerelyjapan.utils.SecretTokens;
import org.springframework.stereotype.Service;

@Service
public class UserAccountConfirmationServiceImpl implements UserAccountConfirmationService {

    /** How long the link in the sign-up email works. After that, "Forgot password" confirms the address too. */
    static final Duration LINK_VALIDITY = Duration.ofDays(7);

    private final ConfirmationRepository confirmationRepository;
    private final UserService userService;

    public UserAccountConfirmationServiceImpl(ConfirmationRepository confirmationRepository, UserService userService) {

        this.confirmationRepository = confirmationRepository;
        this.userService = userService;
    }

    @Override
    public void saveVerificationToken(UserAccountConfirmation confirmation) {

            this.confirmationRepository.save(confirmation);
    }

    @Override
    public UserAccountConfirmation getVerificationToken(String token) {

        return this.confirmationRepository.findByToken(SecretTokens.hash(token));
    }

    @Override
    public boolean isLinkValid(String token) {

        return isValid(this.getVerificationToken(token));
    }

    private static boolean isValid(UserAccountConfirmation confirmation) {

        return confirmation != null && !confirmation.getCreatedOn().plus(LINK_VALIDITY).isBefore(LocalDateTime.now());
    }

    @Override
    public boolean accountVerification(String token) {

        final UserAccountConfirmation confirmation = this.getVerificationToken(token);

        if (!isValid(confirmation)) {
            return false;
        }

        final User user = confirmation.getUser();

        user.setEnabled(true);

        this.userService.saveEnabledUser(user);

        this.deleteVerificationToken(confirmation);

        return true;
    }

    private void deleteVerificationToken(UserAccountConfirmation confirmation) {

        this.confirmationRepository.delete(confirmation);
    }
}
