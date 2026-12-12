package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.model.dto.ContactDTO;

public interface EmailService {

    void sendSimpleEmail(ContactDTO contactDTO);

    void sendHtmlVerificationEmail(String name, String to, String token);

    void sendEmailChangeConfirmation(String name, String newEmail, String token);

    void sendEmailChangedNotice(String name, String oldEmail, String newEmail);

    void sendPasswordChangedNotice(String name, String email);

    void sendPasswordResetLink(String name, String email, String token);
    void sendAccountDeletedNotice(String name, String email);

}
