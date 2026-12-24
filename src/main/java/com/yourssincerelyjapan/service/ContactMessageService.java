package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.model.dto.ContactDTO;

public interface ContactMessageService {

    /** Keeps the message and emails it to the site's inbox. When this returns, it can't get lost any more. */
    void receive(ContactDTO contactDTO);
}
