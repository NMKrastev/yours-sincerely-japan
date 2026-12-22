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

    /**
     * The action name the button for a new password on the account page sends.
     */
    String PASSWORD_CHANGE_ACTION = "password_change";

    /**
     * The action name the form behind an emailed "forgot password" link sends.
     */
    String PASSWORD_RESET_ACTION = "password_reset";

    /**
     * The action name the "Delete my account" button sends.
     */
    String ACCOUNT_DELETION_ACTION = "account_deletion";

    Optional<ReCaptchaResponseDTO> verify(String token);

    /**
     * Asks Google about the token and decides whether the visitor may go on with the given action. Every form that makes
     * the site send an email needs this check, except those for admins: the email service asks for it.
     */
    boolean isHuman(String token, String expectedAction);
}
