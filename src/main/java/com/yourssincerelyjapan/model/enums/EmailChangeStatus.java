package com.yourssincerelyjapan.model.enums;

/**
 * Outcome of asking for, or confirming, an email change.
 */
public enum EmailChangeStatus {
    /** A confirmation link was sent to the new address. */
    SENT,
    WRONG_PASSWORD,
    /** Too many wrong passwords in a short time: not even the right one counts for a while. */
    TOO_MANY_PASSWORDS,
    /** This member has asked for many links today. */
    TOO_MANY_LINKS,
    INVALID_EMAIL,
    SAME_EMAIL,
    EMAIL_TAKEN,
    /** The new address is now the account's email. */
    CONFIRMED,
    /** The link is unknown, already used or expired. */
    LINK_INVALID
}
