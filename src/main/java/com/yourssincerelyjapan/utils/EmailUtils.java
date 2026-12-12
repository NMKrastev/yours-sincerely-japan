package com.yourssincerelyjapan.utils;

import java.net.URI;

import static com.yourssincerelyjapan.constant.EmailConstant.EMAIL_CHANGE_URL;
import static com.yourssincerelyjapan.constant.EmailConstant.PASSWORD_RESET_URL;
import static com.yourssincerelyjapan.constant.EmailConstant.VERIFICATION_URL;

public class EmailUtils {

    /**
     * The site's public address without a trailing slash (yours.sincerely.japan.site.base-url).
     */
    public static String siteUrl(String baseUrl) {

        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    /**
     * The site's host name, e.g. yourssincerelyjapan.com, for showing in emails.
     */
    public static String siteHost(String baseUrl) {

        final String host = URI.create(siteUrl(baseUrl)).getHost();
        return host != null ? host : siteUrl(baseUrl);
    }

    /**
     * The account confirmation link, on the site's public address.
     */
    public static String getVerificationUrl(String baseUrl, String token) {

        return siteUrl(baseUrl) + String.format(VERIFICATION_URL, token);
    }

    /**
     * The link that confirms a new email address.
     */
    public static String getEmailChangeUrl(String baseUrl, String token) {

        return siteUrl(baseUrl) + String.format(EMAIL_CHANGE_URL, token);
    }

    public static String getPasswordResetUrl(String baseUrl, String token) {

        return siteUrl(baseUrl) + String.format(PASSWORD_RESET_URL, token);
    }
}
