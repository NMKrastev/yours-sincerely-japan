package com.yourssincerelyjapan.exception;

/** The change would leave the site without an admin who can sign in, and nobody there could give the role back. */
public class LastAdminException extends RuntimeException {

    public LastAdminException() {
        super("The site needs at least one admin who can sign in. Make somebody else an admin first.");
    }
}
