package com.yourssincerelyjapan.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "google.recaptcha")
@Getter
@Setter
public class ReCaptchaConfig {

    private String siteKey;

    private String secretKey;

    /**
     * Lowest reCAPTCHA v3 score (0.0 = likely a bot, 1.0 = likely a human) still accepted. Ignored for v2 keys.
     */
    private double minScore = 0.5;
}
