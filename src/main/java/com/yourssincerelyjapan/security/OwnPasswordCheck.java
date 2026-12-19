package com.yourssincerelyjapan.security;

import com.yourssincerelyjapan.model.entity.User;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * My profile asks for the password again before anything important changes. Whoever finds a device that is still
 * signed in must not be able to guess it there without end.
 */
@Component
public class OwnPasswordCheck {

    public enum Result { RIGHT, WRONG, TOO_MANY }

    private final PasswordEncoder passwordEncoder;
    private final AttemptLimits attemptLimits;

    public OwnPasswordCheck(PasswordEncoder passwordEncoder, AttemptLimits attemptLimits) {
        this.passwordEncoder = passwordEncoder;
        this.attemptLimits = attemptLimits;
    }

    public Result check(User user, String password) {

        // Counted before the check, so many tries sent at the same moment can't all get in.
        if (!this.attemptLimits.tryOwnPassword(user.getId())) {
            return Result.TOO_MANY;
        }

        if (password == null || !this.passwordEncoder.matches(password, user.getPassword())) {
            return Result.WRONG;
        }

        this.attemptLimits.ownPasswordWasRight(user.getId());
        return Result.RIGHT;
    }
}
