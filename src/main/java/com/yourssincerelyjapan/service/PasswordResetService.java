package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.model.enums.PasswordResetStatus;

import java.util.Optional;

public interface PasswordResetService {

    /**
     * Emails a reset link if an account has this address and the limits allow it. Says nothing about whether
     * the account exists. Returns false only when this IP address has asked too often.
     */
    boolean requestReset(String email, String ip);

    /** True when the link is known and less than an hour old. */
    boolean isLinkValid(String token);

    /** The id of the member a valid link belongs to. */
    Optional<Long> memberOf(String token);

    PasswordResetStatus resetPassword(String token, String newPassword, String confirmPassword);
}
