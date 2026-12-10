package com.yourssincerelyjapan.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    void emailMessageContainsVerificationUrl() {
        assertTrue(EmailUtils.getEmailMessage("https://site.example", "Ana", "t1")
                .contains("https://site.example/users/account-verification?token=t1"));
    }
}
