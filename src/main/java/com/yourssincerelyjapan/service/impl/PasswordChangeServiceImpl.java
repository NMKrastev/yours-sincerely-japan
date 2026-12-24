package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.utils.AfterCommit;
import com.yourssincerelyjapan.security.AttemptLimits;
import com.yourssincerelyjapan.security.OwnPasswordCheck;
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
    private final OwnPasswordCheck ownPasswordCheck;
    private final AttemptLimits attemptLimits;

    public PasswordChangeServiceImpl(UserRepository userRepository, PasswordEncoder passwordEncoder,
                                     EmailService emailService, UserSignOut userSignOut,
                                     OwnPasswordCheck ownPasswordCheck, AttemptLimits attemptLimits) {

        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.userSignOut = userSignOut;
        this.ownPasswordCheck = ownPasswordCheck;
        this.attemptLimits = attemptLimits;
    }

    @Override
    @Transactional
    public PasswordChangeStatus changePassword(UserDetails principal, String currentPassword,
                                               String newPassword, String confirmPassword,
                                               String currentSessionId) {

        final User user = this.userRepository.findByEmail(principal.getUsername()).orElseThrow();

        switch (this.ownPasswordCheck.check(user, currentPassword)) {
            case WRONG -> { return PasswordChangeStatus.WRONG_PASSWORD; }
            case TOO_MANY -> { return PasswordChangeStatus.TOO_MANY_PASSWORDS; }
            case RIGHT -> { }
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

        // Each change sends an email, so a program could use up the site's emails by changing to and fro.
        if (!this.attemptLimits.tryPasswordChange(user.getId())) {
            return PasswordChangeStatus.TOO_MANY_CHANGES;
        }

        user.setPassword(this.passwordEncoder.encode(newPassword));
        // A waiting change of email address may have been asked for by someone who knew the old password.
        user.cancelPendingEmailChange();
        // So may a "forgot password" link.
        user.cancelPasswordReset();
        user.setModifiedOn(LocalDateTime.now());
        this.userRepository.save(user);

        this.userSignOut.everywhereExcept(user.getEmail(), currentSessionId);
        AfterCommit.send(() -> this.emailService.sendPasswordChangedNotice(user.getFullName(), user.getEmail()));

        return PasswordChangeStatus.CHANGED;
    }
}
