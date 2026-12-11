package com.yourssincerelyjapan.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EmailUtilsTest {

    @Test
    void verificationUrlUsesConfiguredBaseUrl() {
        assertEquals("https://yours-sincerely-japan.example/users/account-verification?token=abc",
                EmailUtils.getVerificationUrl("https://yours-sincerely-japan.example", "abc"));
    }

    @Test
    void verificationUrlIgnoresTrailingSlash() {
        assertEquals("https://yours-sincerely-japan.example/users/account-verification?token=abc",
                EmailUtils.getVerificationUrl("https://yours-sincerely-japan.example/", "abc"));
    }

    @Test
    void siteHostIsTheDomainOnly() {
        assertEquals("yourssincerelyjapan.com", EmailUtils.siteHost("https://yourssincerelyjapan.com/"));
        assertEquals("localhost", EmailUtils.siteHost("http://localhost:8080"));
    }
}
