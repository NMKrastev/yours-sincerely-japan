package com.yourssincerelyjapan.logging;

import java.util.regex.Pattern;

/** Replaces the name in email addresses: "yuki@gmail.com" becomes "***@gmail.com". The domain still helps to find a problem. */
final class EmailMask {

    /** At most 64 letters before the @, as in real addresses, so a long text is searched quickly. */
    private static final Pattern ADDRESS = Pattern.compile(
            "(?:\"[^\"\\s@]{1,64}\"|(?:[\\p{L}\\p{N}._%+!#$&*/?^`{|}~-]|(?<=\\w)'(?=\\w)){1,64})@"
            + "(?=\\[[\\w.:]{2,60}]|[\\p{L}\\p{N}-]{1,63}(?:\\.[\\p{L}\\p{N}-]{1,63}){0,8}\\.\\p{L}{2,})");

    private EmailMask() {
    }

    static String mask(String text) {

        return text == null || text.indexOf('@') < 0 ? text : ADDRESS.matcher(text).replaceAll("***@");
    }
}
