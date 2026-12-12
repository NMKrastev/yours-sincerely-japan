package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.model.enums.AccountDeletionStatus;
import org.springframework.security.core.userdetails.UserDetails;

public interface AccountDeletionService {

    /**
     * Deletes the account and everything it created: articles (with their photos and comments), comments,
     * the profile picture, the sign-up confirmation and the saved copies of emails to or from it.
     * Signs the user out everywhere.
     */
    void deleteAccount(Long userId);

    /** A user deleting their own account, after typing their password and ticking the confirmation box. */
    AccountDeletionStatus deleteOwnAccount(UserDetails principal, String currentPassword, boolean confirmed);
}
