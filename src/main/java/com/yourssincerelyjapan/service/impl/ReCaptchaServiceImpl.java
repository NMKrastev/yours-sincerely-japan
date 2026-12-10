package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.config.ReCaptchaConfig;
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
import java.util.Optional;

import static com.yourssincerelyjapan.constant.ReCaptchaConstant.*;

@Service
public class ReCaptchaServiceImpl implements ReCaptchaService {

    private static final Logger LOGGER = LoggerFactory.getLogger(ReCaptchaServiceImpl.class);

    private final RestClient restClient;
    private final ReCaptchaConfig reCaptchaConfig;

    public ReCaptchaServiceImpl(RestClient restClient, ReCaptchaConfig reCaptchaConfig) {
        this.restClient = restClient;
        this.reCaptchaConfig = reCaptchaConfig;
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
