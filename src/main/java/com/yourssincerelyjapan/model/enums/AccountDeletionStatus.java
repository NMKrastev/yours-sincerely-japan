package com.yourssincerelyjapan.model.enums;

/** Outcomes of deleting your own account from My profile. */
public enum AccountDeletionStatus {
    DELETED,
    /** reCAPTCHA couldn't tell that a person sent the form. */
    NOT_CHECKED,
    WRONG_PASSWORD,
    /** Too many wrong passwords in a short time: not even the right one counts for a while. */
    TOO_MANY_PASSWORDS,
    NOT_CONFIRMED,
    ADMIN_CANNOT_DELETE_SELF
}
