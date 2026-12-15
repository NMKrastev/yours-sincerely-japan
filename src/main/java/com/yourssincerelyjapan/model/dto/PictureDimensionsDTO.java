package com.yourssincerelyjapan.model.dto;

/**
 * A picture's width and height in pixels. Share previews read them, so Facebook can show the picture the first time
 * a link is shared instead of waiting until it has fetched the picture itself.
 */
public record PictureDimensionsDTO(int width, int height) {
}
