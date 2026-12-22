package com.yourssincerelyjapan.model.enums;

/**
 * Outcome of changing the password from My profile.
 */
public enum PasswordChangeStatus {
    CHANGED,
    /** reCAPTCHA couldn't tell that a person sent the form. */
    NOT_CHECKED,
    WRONG_PASSWORD,
    /** Too many wrong passwords in a short time: not even the right one counts for a while. */
    TOO_MANY_PASSWORDS,
    /** This member has changed the password many times today. */
    TOO_MANY_CHANGES,
    MISMATCH,
    TOO_WEAK,
    SAME_AS_CURRENT
}
