package com.yourssincerelyjapan.constant;

public enum EmailConstant {

    ;
    public static final String VERIFICATION_URL = "/users/account-verification?token=%s";

    public static final String MESSAGE_TEMPLATE = "emails/message";
    public static final String EMAIL_ENCODING = "UTF-8";
    public static final String MESSAGE_FROM = "Message from: %s";

    public static final String SUBJECT_CONFIRM_EMAIL = "Confirm your email address";
    public static final String PREHEADER_CONFIRM_EMAIL = "One click to activate your account.";
    public static final String TEXT_WELCOME = "Thanks for joining %s.";
    public static final String TEXT_CONFIRM_EMAIL = "Please confirm your email address to activate your account. "
            + "Once it's confirmed, you can sign in, write articles and join the conversation.";
    public static final String BUTTON_CONFIRM_EMAIL = "Confirm email";
    public static final String FOOTER_SIGN_UP = "You received this email because this address was used to sign up at %s. "
            + "If that wasn't you, you can safely ignore it.";
}
