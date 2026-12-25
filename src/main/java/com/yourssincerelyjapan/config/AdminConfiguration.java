package com.yourssincerelyjapan.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "yours.sincerely.japan.admin")
public class AdminConfiguration {

    private String fullName;

    private String email;

    private String password;
}
