package com.yourssincerelyjapan.exception;

/**
 * The server is already working on as many photos as it safely can, and this one waited too long for its turn.
 * Shown to the writer like an unreadable photo, with what they typed kept, so they can simply send it again.
 */
public class PicturesBusyException extends UnreadablePictureException {

    public PicturesBusyException() {
        super("The site is busy with other photos right now. Please send it again in a minute.", true);
    }
}
