package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.model.enums.PasswordChangeStatus;
import org.springframework.security.core.userdetails.UserDetails;

public interface PasswordChangeService {

    /**
     * Changes the password after checking the current one. Every other signed-in session of the
     * account ends; the one identified by {@code currentSessionId} stays signed in.
     */
    PasswordChangeStatus changePassword(UserDetails principal, String currentPassword,
                                        String newPassword, String confirmPassword,
                                        String currentSessionId);
}
