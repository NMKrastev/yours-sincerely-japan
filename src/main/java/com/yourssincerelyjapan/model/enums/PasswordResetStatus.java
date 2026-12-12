package com.yourssincerelyjapan.model.enums;

/** Outcomes of setting a new password with a "forgot password" link. */
public enum PasswordResetStatus {
    RESET,
    LINK_INVALID,
    MISMATCH,
    TOO_WEAK
}
