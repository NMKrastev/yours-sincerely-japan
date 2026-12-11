package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.model.dto.ContactDTO;

public interface EmailService {

    void sendSimpleEmail(ContactDTO contactDTO);

    void sendHtmlVerificationEmail(String name, String to, String token);

}
