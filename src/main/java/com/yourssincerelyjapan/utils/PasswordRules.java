package com.yourssincerelyjapan.utils;

import java.util.regex.Pattern;

import static com.yourssincerelyjapan.constant.DTOValidationMessage.PASSWORD_REGEX;

/** The password rules from sign-up, shared by password change and reset. */
public final class PasswordRules {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_LENGTH = 64;
    private static final Pattern PATTERN = Pattern.compile(PASSWORD_REGEX);

    private PasswordRules() {
    }

    /**
     * 8–64 characters with a digit, a lowercase and an uppercase letter. No sign is asked for and long ones are fine, so
     * the passwords that phones, browsers and password managers suggest are accepted. Signing in doesn't check the
     * rules, only the password.
     */
    public static boolean isStrongEnough(String password) {
        return password != null
                && password.length() >= MIN_LENGTH
                && password.length() <= MAX_LENGTH
                && PATTERN.matcher(password).matches();
    }
}
