package com.yourssincerelyjapan.media;

/** Picture bytes ready to store or serve. */
public record EncodedImage(byte[] bytes, String contentType, String extension) {
}
