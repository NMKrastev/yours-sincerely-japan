package com.yourssincerelyjapan.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/**
 * Google's siteverify answer. {@code score} and {@code action} are only sent for reCAPTCHA v3 keys.
 */
@Getter
@Setter
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ReCaptchaResponseDTO {

    private boolean success;

    private Double score;

    private String action;

    private String hostname;

    @JsonProperty("error-codes")
    private List<String> errorCodes;
}
