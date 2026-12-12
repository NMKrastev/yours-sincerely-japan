package com.yourssincerelyjapan.model.enums;

/**
 * Outcome of changing the password from My profile.
 */
public enum PasswordChangeStatus {
    CHANGED,
    WRONG_PASSWORD,
    MISMATCH,
    TOO_WEAK,
    SAME_AS_CURRENT
}
