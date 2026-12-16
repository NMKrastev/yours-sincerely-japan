package com.yourssincerelyjapan.model.enums;

/**
 * Outcome of changing the password from My profile.
 */
public enum PasswordChangeStatus {
    CHANGED,
    WRONG_PASSWORD,
    /** Too many wrong passwords in a short time: not even the right one counts for a while. */
    TOO_MANY_PASSWORDS,
    MISMATCH,
    TOO_WEAK,
    SAME_AS_CURRENT
}
