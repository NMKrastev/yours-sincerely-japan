package com.yourssincerelyjapan.model.enums;

/**
 * Outcome of asking for, or confirming, an email change.
 */
public enum EmailChangeStatus {
    /** An email was sent to the new address: the confirmation link, or that it already has an account. */
    SENT,
    /** reCAPTCHA couldn't tell that a person sent the form. */
    NOT_CHECKED,
    WRONG_PASSWORD,
    /** Too many wrong passwords in a short time: not even the right one counts for a while. */
    TOO_MANY_PASSWORDS,
    /** This member has asked for many links today. */
    TOO_MANY_LINKS,
    INVALID_EMAIL,
    SAME_EMAIL,
    /** Only for an opened link: the address got an account after it was sent. */
    EMAIL_TAKEN,
    /** The new address is now the account's email. */
    CONFIRMED,
    /** The link is unknown, already used or expired. */
    LINK_INVALID
}
