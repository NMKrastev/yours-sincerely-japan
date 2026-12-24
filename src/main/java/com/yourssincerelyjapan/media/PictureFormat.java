package com.yourssincerelyjapan.media;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * The kinds of picture files the site reads. What a file is, is decided by its first bytes: its name and its type
 * come from whoever sent it. Java can read more kinds (TIFF, BMP), but nobody needs them here.
 */
enum PictureFormat {

    JPEG("jpeg"), PNG("png"), GIF("gif"), WEBP("webp");

    private static final byte[] PNG_START = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

    private final String readerName;

    PictureFormat(String readerName) {
        this.readerName = readerName;
    }

    /** The name ImageIO knows the format by. */
    String readerName() {
        return this.readerName;
    }

    static Optional<PictureFormat> of(byte[] data) {

        if (startsWith(data, 0, new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF})) {
            return Optional.of(JPEG);
        }
        if (startsWith(data, 0, PNG_START)) {
            return Optional.of(PNG);
        }
        if (startsWith(data, 0, ascii("GIF87a")) || startsWith(data, 0, ascii("GIF89a"))) {
            return Optional.of(GIF);
        }
        if (startsWith(data, 0, ascii("RIFF")) && startsWith(data, 8, ascii("WEBP"))) {
            return Optional.of(WEBP);
        }
        return Optional.empty();
    }

    static boolean startsWith(byte[] data, int at, byte[] start) {

        if (at < 0 || data.length - at < start.length) {
            return false;
        }
        for (int i = 0; i < start.length; i++) {
            if (data[at + i] != start[i]) {
                return false;
            }
        }
        return true;
    }

    static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }
}
