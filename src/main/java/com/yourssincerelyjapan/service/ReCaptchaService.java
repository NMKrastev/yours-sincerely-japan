package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.model.dto.ReCaptchaResponseDTO;

import java.util.Optional;

public interface ReCaptchaService {

    /**
     * The action name the registration form's button sends (its {@code data-action}).
     */
    String REGISTER_ACTION = "register";

    /**
     * The action name the contact form's button sends.
     */
    String CONTACT_ACTION = "contact";

    Optional<ReCaptchaResponseDTO> verify(String token);

    /**
     * Asks Google about the token and decides whether the visitor may go on with the given action.
     */
    boolean isHuman(String token, String expectedAction);
}
