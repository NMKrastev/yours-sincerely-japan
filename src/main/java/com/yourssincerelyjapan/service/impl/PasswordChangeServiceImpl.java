package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.PasswordChangeStatus;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.service.EmailService;
import com.yourssincerelyjapan.service.PasswordChangeService;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.yourssincerelyjapan.security.UserSignOut;
import com.yourssincerelyjapan.utils.PasswordRules;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;


@Service
public class PasswordChangeServiceImpl implements PasswordChangeService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final UserSignOut userSignOut;

    public PasswordChangeServiceImpl(UserRepository userRepository, PasswordEncoder passwordEncoder,
                                     EmailService emailService, UserSignOut userSignOut) {

        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.userSignOut = userSignOut;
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

        if (!PasswordRules.isStrongEnough(newPassword)) {
            return PasswordChangeStatus.TOO_WEAK;
        }

        if (this.passwordEncoder.matches(newPassword, user.getPassword())) {
            return PasswordChangeStatus.SAME_AS_CURRENT;
        }

        user.setPassword(this.passwordEncoder.encode(newPassword));
        user.setModifiedOn(LocalDateTime.now());
        this.userRepository.save(user);

        this.userSignOut.everywhereExcept(user.getEmail(), currentSessionId);
        this.emailService.sendPasswordChangedNotice(user.getFullName(), user.getEmail());

        return PasswordChangeStatus.CHANGED;
    }
}
