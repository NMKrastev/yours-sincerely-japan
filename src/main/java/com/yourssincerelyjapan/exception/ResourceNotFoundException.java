package com.yourssincerelyjapan.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * A page asked for something that doesn't exist (an unknown article, user, comment or category).
 * Spring turns it into a 404 and shows templates/error/404.html.
 */
@ResponseStatus(HttpStatus.NOT_FOUND)
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
