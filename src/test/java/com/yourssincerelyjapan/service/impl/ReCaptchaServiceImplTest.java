package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.config.ReCaptchaConfig;
import com.yourssincerelyjapan.config.SiteConfiguration;
import com.yourssincerelyjapan.model.dto.ReCaptchaResponseDTO;
import com.yourssincerelyjapan.security.AttemptLimits;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.client.RestClient;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;

import static com.yourssincerelyjapan.service.ReCaptchaService.REGISTER_ACTION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class ReCaptchaServiceImplTest {

    private final AttemptLimits limits = mock(AttemptLimits.class);
    private ReCaptchaServiceImpl service;

    @BeforeEach
    void setUp() {
        ReCaptchaConfig reCaptchaConfig = new ReCaptchaConfig();
        reCaptchaConfig.setMinScore(0.5);
        SiteConfiguration siteConfiguration = new SiteConfiguration();
        siteConfiguration.setBaseUrl("https://yourssincerelyjapan.com");
        service = new ReCaptchaServiceImpl(RestClient.create(), reCaptchaConfig, siteConfiguration, this.limits);
    }

    private static ReCaptchaResponseDTO response(boolean success, Double score, String action, String hostname) {
        ReCaptchaResponseDTO dto = new ReCaptchaResponseDTO();
        dto.setSuccess(success);
        dto.setScore(score);
        dto.setAction(action);
        dto.setHostname(hostname);
        return dto;
    }

    @Test
    void aFormWithoutAnAnswerIsNotFromAPerson() {
        final RestClient google = mock(RestClient.class);
        final ReCaptchaServiceImpl asked = new ReCaptchaServiceImpl(google, new ReCaptchaConfig(), new SiteConfiguration(), this.limits);

        for (String answer : new String[]{null, "", "  "}) {
            assertThat(asked.isHuman(answer, REGISTER_ACTION)).isFalse();
        }
        verifyNoInteractions(google);
    }

    @Test
    void googleIsntAskedAboutTooManyFormsFromOneAddress() {
        final RestClient google = mock(RestClient.class);
        final MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("203.0.113.9");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        try {
            assertThat(new ReCaptchaServiceImpl(google, new ReCaptchaConfig(), new SiteConfiguration(), this.limits)
                    .isHuman("an answer", REGISTER_ACTION)).isFalse();
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
        verify(this.limits).tryPersonCheck("203.0.113.9");
        verifyNoInteractions(google);
    }

    @Test
    void v3HumanScoreIsAccepted() {
        assertThat(service.accepts(response(true, 0.9, REGISTER_ACTION, "yourssincerelyjapan.com"), REGISTER_ACTION)).isTrue();
    }

    @Test
    void v3ScoreAtTheLimitIsAccepted() {
        assertThat(service.accepts(response(true, 0.5, REGISTER_ACTION, "yourssincerelyjapan.com"), REGISTER_ACTION)).isTrue();
    }

    @Test
    void v3BotScoreIsRejected() {
        assertThat(service.accepts(response(true, 0.1, REGISTER_ACTION, "yourssincerelyjapan.com"), REGISTER_ACTION)).isFalse();
    }

    @Test
    void v3TokenForAnotherActionIsRejected() {
        assertThat(service.accepts(response(true, 0.9, "login", "yourssincerelyjapan.com"), REGISTER_ACTION)).isFalse();
    }

    @Test
    void tokenFromAnotherSiteIsRejected() {
        assertThat(service.accepts(response(true, 0.9, REGISTER_ACTION, "evil.example"), REGISTER_ACTION)).isFalse();
    }

    @Test
    void unsuccessfulVerificationIsRejected() {
        ReCaptchaResponseDTO dto = response(false, null, null, null);
        dto.setErrorCodes(List.of("invalid-input-response"));
        assertThat(service.accepts(dto, REGISTER_ACTION)).isFalse();
    }

    @Test
    void v2SuccessWithoutScoreIsAccepted() {
        assertThat(service.accepts(response(true, null, null, "yourssincerelyjapan.com"), REGISTER_ACTION)).isTrue();
    }

    @Test
    void hostnameIsComparedWithoutCase() {
        assertThat(service.accepts(response(true, 0.7, REGISTER_ACTION, "YoursSincerelyJapan.com"), REGISTER_ACTION)).isTrue();
    }
}
