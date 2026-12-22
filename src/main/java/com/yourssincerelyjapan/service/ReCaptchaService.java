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

    /**
     * The action name the "Forgot your password?" form's button sends.
     */
    String FORGOT_PASSWORD_ACTION = "forgot_password";

    /**
     * The action name the report form's button sends.
     */
    String REPORT_ACTION = "report";

    /**
     * The action name the button for a new email address sends.
     */
    String EMAIL_CHANGE_ACTION = "email_change";

    Optional<ReCaptchaResponseDTO> verify(String token);

    /**
     * Asks Google about the token and decides whether the visitor may go on with the given action. Every form that makes
     * the site send an email for a visitor, or to an address somebody typed, needs this check: the email service asks
     * for it.
     */
    boolean isHuman(String token, String expectedAction);
}
