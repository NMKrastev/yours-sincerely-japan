package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.model.enums.EmailChangeStatus;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * Changes a user's email in two steps: the current password is checked and a link is sent to the
 * new address; the change happens only when that link is opened.
 */
public interface EmailChangeService {

    EmailChangeStatus requestChange(UserDetails principal, String newEmail, String currentPassword);

    /** Whether the link still works. Changes nothing. */
    boolean isLinkValid(String token);

    EmailChangeStatus confirmChange(String token);
}
