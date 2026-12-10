package com.yourssincerelyjapan.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Where the site is reached from outside, used for links in emails (e.g. account confirmation).
 */
@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "yours.sincerely.japan.site")
public class SiteConfiguration {

    private String baseUrl = "http://localhost:8080";
}
