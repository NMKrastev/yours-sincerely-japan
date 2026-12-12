package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.PasswordChangeStatus;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.service.EmailService;
import com.yourssincerelyjapan.service.PasswordChangeService;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.regex.Pattern;

import static com.yourssincerelyjapan.constant.DTOValidationMessage.PASSWORD_REGEX;

@Service
public class PasswordChangeServiceImpl implements PasswordChangeService {

    private static final Pattern PASSWORD_PATTERN = Pattern.compile(PASSWORD_REGEX);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final SessionRegistry sessionRegistry;

    public PasswordChangeServiceImpl(UserRepository userRepository, PasswordEncoder passwordEncoder,
                                     EmailService emailService, SessionRegistry sessionRegistry) {

        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.sessionRegistry = sessionRegistry;
    }

    @Override
    @Transactional
    public PasswordChangeStatus changePassword(UserDetails principal, String currentPassword,
                                               String newPassword, String confirmPassword,
                                               String currentSessionId) {

        final User user = this.userRepository.findByEmail(principal.getUsername()).orElseThrow();

        if (currentPassword == null || !this.passwordEncoder.matches(currentPassword, user.getPassword())) {
            return PasswordChangeStatus.WRONG_PASSWORD;
        }

        if (newPassword == null || !newPassword.equals(confirmPassword)) {
            return PasswordChangeStatus.MISMATCH;
        }

        // The same rules as at sign-up.
        if (newPassword.length() < 8 || newPassword.length() > 20 || !PASSWORD_PATTERN.matcher(newPassword).matches()) {
            return PasswordChangeStatus.TOO_WEAK;
        }

        if (this.passwordEncoder.matches(newPassword, user.getPassword())) {
            return PasswordChangeStatus.SAME_AS_CURRENT;
        }

        user.setPassword(this.passwordEncoder.encode(newPassword));
        user.setModifiedOn(LocalDateTime.now());
        this.userRepository.save(user);

        this.signOutOtherSessions(user.getEmail(), currentSessionId);
        this.emailService.sendPasswordChangedNotice(user.getFullName(), user.getEmail());

        return PasswordChangeStatus.CHANGED;
    }

    private void signOutOtherSessions(String email, String currentSessionId) {

        for (Object principal : this.sessionRegistry.getAllPrincipals()) {
            if (principal instanceof UserDetails details && details.getUsername().equalsIgnoreCase(email)) {
                this.sessionRegistry.getAllSessions(details, false).stream()
                        .filter(session -> !session.getSessionId().equals(currentSessionId))
                        .forEach(SessionInformation::expireNow);
            }
        }
    }
}
