package com.yourssincerelyjapan.model.dto;

/**
 * Decoded image bytes and the content type to serve them with.
 */
public record ImageContentDTO(String contentType, byte[] data) {
}
