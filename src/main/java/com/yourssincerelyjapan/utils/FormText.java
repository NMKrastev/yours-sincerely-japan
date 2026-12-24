package com.yourssincerelyjapan.utils;

import java.util.regex.Pattern;

/**
 * Cuts a text from a form to a little over its limit. The form still refuses it as too long, but a made-up one of a
 * million characters isn't kept or sent back whole: many of those at once could fill the server's memory.
 */
public final class FormText {

    /**
     * Any character that isn't a space, a control character or an invisible one. Emoji newer than this Java count as
     * written too, which is why it isn't the shorter \p{C}.
     */
    public static final String SOMETHING_WRITTEN = "(?s).*[^\\s\\p{Z}\\p{Cc}\\p{Cf}].*";

    private static final Pattern WRITTEN = Pattern.compile(SOMETHING_WRITTEN);

    private FormText() {
    }

    /** Like String.isBlank, but a no-break space or a zero-width space is nothing written either. */
    public static boolean isEmpty(String text) {
        return text == null || !WRITTEN.matcher(text).matches();
    }

    /** One character more than allowed is enough to be refused. */
    public static String cut(String text, int limit) {
        if (text == null || text.length() <= limit) {
            return text;
        }
        return text.substring(0, splitsEmoji(text, limit + 1) ? limit + 2 : limit + 1);
    }

    /** At most this many characters from the start of the text. */
    public static String start(String text, int length) {
        if (text.length() <= length) {
            return text;
        }
        return text.substring(0, splitsEmoji(text, length) ? length - 1 : length);
    }

    /** An emoji, and some rare kanji, take two characters. Half of one is shown as "?" or an empty box. */
    private static boolean splitsEmoji(String text, int at) {
        return at > 0 && at < text.length()
                && Character.isHighSurrogate(text.charAt(at - 1)) && Character.isLowSurrogate(text.charAt(at));
    }

    /** The same for a text of several lines: browsers send a line break as two characters but count it as one. */
    public static String cutLines(String text, int limit) {
        return text == null ? null : cut(text.replace("\r\n", "\n"), limit);
    }
}
