package com.yourssincerelyjapan.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * An uploaded photo can't be read, or is too large to open, so no clean copies can be made of it. It isn't kept:
 * the uploaded file itself may hold hidden details, such as where the photo was taken.
 */
@ResponseStatus(HttpStatus.BAD_REQUEST)
public class UnreadablePictureException extends RuntimeException {

    public UnreadablePictureException(String fileName) {
        super(String.format("We can't read %s. Please use a JPEG, PNG or WebP photo of up to 50 megapixels.",
                fileName == null || fileName.isBlank() ? "this photo" : fileName));
    }

    protected UnreadablePictureException(String message, boolean ownMessage) {
        super(message);
    }
}
