package com.yourssincerelyjapan.utils;

import java.text.Normalizer;
import java.util.regex.Pattern;

/**
 * A name goes into the greeting of our emails. With a link in it, somebody could sign up with another person's email
 * address and have the site send them that link.
 */
public final class NameRules {

    /**
     * What mail programs turn into a link: a web address, an email address or a phone number. A web address has a dot
     * with the next letters right after it, so "J. R. Smith" and "J.R. Smith" are fine, but "J.R.Smith" needs a space.
     * "。" works as a dot in Japanese addresses. Five digits without a letter between them count as a phone number, so
     * "Yuki1995" is fine. One "/" is too: "Ravi s/o Kumar" is a real name. The same check is in
     * validateRegistrationForm.js and validateEditUserProfile.js.
     */
    private static final Pattern LINK = Pattern.compile("//|[@:]|[.。](?:\\p{N}|[\\p{L}\\p{M}]{2})"
            + "|\\p{N}(?:[^\\p{L}\\p{N}]*\\p{N}){4}");
    private static final Pattern INVISIBLE = Pattern.compile("[\\p{Cc}\\p{Cf}]");

    private NameRules() {
    }

    public static boolean hasLink(String name) {

        if (name == null) {
            return false;
        }

        // Wide signs such as "．" and "＠" become the usual ones, as they do in a browser's address bar.
        final String plain = Normalizer.normalize(name, Normalizer.Form.NFKC);

        return LINK.matcher(INVISIBLE.matcher(plain).replaceAll("")).find();
    }
}
