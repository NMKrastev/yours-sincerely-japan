package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.config.ReCaptchaConfig;
import com.yourssincerelyjapan.config.SiteConfiguration;
import com.yourssincerelyjapan.model.dto.ReCaptchaResponseDTO;
import com.yourssincerelyjapan.service.ReCaptchaService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriBuilder;

import java.net.URI;
import java.util.Objects;
import java.util.Optional;

import static com.yourssincerelyjapan.constant.ReCaptchaConstant.*;

@Service
public class ReCaptchaServiceImpl implements ReCaptchaService {

    private static final Logger LOGGER = LoggerFactory.getLogger(ReCaptchaServiceImpl.class);

    private final RestClient restClient;
    private final ReCaptchaConfig reCaptchaConfig;
    private final SiteConfiguration siteConfiguration;

    public ReCaptchaServiceImpl(RestClient restClient, ReCaptchaConfig reCaptchaConfig,
                                SiteConfiguration siteConfiguration) {
        this.restClient = restClient;
        this.reCaptchaConfig = reCaptchaConfig;
        this.siteConfiguration = siteConfiguration;
    }

    @Override
    public boolean isHuman(String token, String expectedAction) {

        // No answer at all means the browser didn't load Google's script, so there is nothing to ask Google.
        if (token == null || token.isBlank()) {
            return false;
        }

        return this.verify(token)
                .map(response -> this.accepts(response, expectedAction))
                .orElse(false);
    }

    /**
     * v2 keys: Google's {@code success} is the verdict. v3 keys always succeed for a real token and
     * add a score, so the score, the action and the site's hostname are checked as well.
     */
    boolean accepts(ReCaptchaResponseDTO response, String expectedAction) {

        if (!response.isSuccess()) {
            LOGGER.warn("reCAPTCHA rejected: {}", response.getErrorCodes());
            return false;
        }

        final String siteHost = URI.create(this.siteConfiguration.getBaseUrl()).getHost();

        if (response.getHostname() != null && !response.getHostname().equalsIgnoreCase(siteHost)) {
            LOGGER.warn("reCAPTCHA rejected: token was issued for {}, not {}", response.getHostname(), siteHost);
            return false;
        }

        if (response.getScore() == null) {
            return true;
        }

        if (!Objects.equals(response.getAction(), expectedAction)) {
            LOGGER.warn("reCAPTCHA rejected: action {} instead of {}", response.getAction(), expectedAction);
            return false;
        }

        if (response.getScore() < this.reCaptchaConfig.getMinScore()) {
            LOGGER.warn("reCAPTCHA rejected: score {} below {}", response.getScore(), this.reCaptchaConfig.getMinScore());
            return false;
        }

        return true;
    }

    @Override
    public Optional<ReCaptchaResponseDTO> verify(String token) {

        final MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add(SECRET, this.reCaptchaConfig.getSecretKey());
        form.add(RESPONSE, token);

        try {
            return Optional.ofNullable(this.restClient
                    .post()
                    .uri(this::buildReCaptchaURI)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(ReCaptchaResponseDTO.class));
        } catch (RestClientException e) {
            LOGGER.error(ON_ERROR_MESSAGE, e);
            return Optional.empty();
        }
    }

    private URI buildReCaptchaURI(UriBuilder uriBuilder) {

        return uriBuilder
                .scheme(SCHEMA)
                .host(HOST)
                .path(PATH)
                .build();
    }
}
