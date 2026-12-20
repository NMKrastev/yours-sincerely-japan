package com.yourssincerelyjapan.media;

/** The versions of a picture that are served. The uploaded original is kept but never served. */
public enum ImageSize {

    /** Article pages and the profile page. */
    LARGE("large"),
    /** Article pages on sharp screens of computers. */
    WIDE("wide"),
    /** Article pages on phones and small screens. */
    MEDIUM("medium"),
    /** Article cards in lists. */
    THUMB("thumb"),
    /** Round profile pictures next to names. */
    SMALL("small");

    private final String fileName;

    ImageSize(String fileName) {
        this.fileName = fileName;
    }

    public String fileName() {
        return this.fileName;
    }
}
