package com.yourssincerelyjapan.model.enums;

/** Outcomes of setting a new password with a "forgot password" link. */
public enum PasswordResetStatus {
    RESET,
    /** reCAPTCHA couldn't tell that a person sent the form. */
    NOT_CHECKED,
    LINK_INVALID,
    MISMATCH,
    TOO_WEAK
}
