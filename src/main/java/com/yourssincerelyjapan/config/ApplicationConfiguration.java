package com.yourssincerelyjapan.config;

import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Configuration
public class ApplicationConfiguration {

    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    static final Duration READ_TIMEOUT = Duration.ofSeconds(15);

    /**
     * HTTP client for the newsdata.io and Google reCAPTCHA calls. Without time limits, a service that accepts a call
     * and never answers would hold up the news, or someone's registration, for good.
     */
    @Bean
    public RestClient restClient(RestClient.Builder restClientBuilder) {
        return withTimeouts(restClientBuilder, CONNECT_TIMEOUT, READ_TIMEOUT);
    }

    static RestClient withTimeouts(RestClient.Builder builder, Duration connect, Duration read) {

        return builder
                .requestFactory(ClientHttpRequestFactoryBuilder.detect()
                        .build(HttpClientSettings.defaults().withTimeouts(connect, read)))
                .build();
    }
}
