package com.yourssincerelyjapan.utils;

/**
 * Cuts a text from a form to a little over its limit. The form still refuses it as too long, but a made-up one of a
 * million characters isn't kept or sent back whole: many of those at once could fill the server's memory.
 */
public final class FormText {

    private FormText() {
    }

    /** One character more than allowed is enough to be refused. */
    public static String cut(String text, int limit) {
        return text == null || text.length() <= limit ? text : text.substring(0, limit + 1);
    }

    /** The same for a text of several lines: browsers send a line break as two characters but count it as one. */
    public static String cutLines(String text, int limit) {
        return text == null ? null : cut(text.replace("\r\n", "\n"), limit);
    }
}
