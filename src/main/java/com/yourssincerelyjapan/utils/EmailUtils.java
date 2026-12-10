package com.yourssincerelyjapan.utils;

import static com.yourssincerelyjapan.constant.EmailConstant.*;

public class EmailUtils {

    public static String getEmailMessage(String baseUrl, String name, String token) {

        return String.format(TEXT_VERIFICATION_CONTENT, name, getVerificationUrl(baseUrl, token));
    }

    /**
     * The account confirmation link, on the site's public address (yours.sincerely.japan.site.base-url).
     */
    public static String getVerificationUrl(String baseUrl, String token) {

        final String host = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;

        return host + String.format(VERIFICATION_URL, token);
    }
}
