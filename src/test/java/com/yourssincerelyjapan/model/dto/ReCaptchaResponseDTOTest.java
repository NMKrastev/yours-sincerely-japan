package com.yourssincerelyjapan.model.dto;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class ReCaptchaResponseDTOTest {

    @Test
    void readsGooglesV3Answer() {
        String json = """
                {"success": false, "score": 0.3, "action": "register", "hostname": "yourssincerelyjapan.com",
                 "challenge_ts": "2026-12-11T17:00:00Z", "error-codes": ["timeout-or-duplicate"]}
                """;

        ReCaptchaResponseDTO dto = JsonMapper.builder().build().readValue(json, ReCaptchaResponseDTO.class);

        assertThat(dto.isSuccess()).isFalse();
        assertThat(dto.getScore()).isEqualTo(0.3);
        assertThat(dto.getAction()).isEqualTo("register");
        assertThat(dto.getHostname()).isEqualTo("yourssincerelyjapan.com");
        assertThat(dto.getErrorCodes()).containsExactly("timeout-or-duplicate");
    }
}
