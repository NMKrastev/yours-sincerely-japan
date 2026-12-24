package com.yourssincerelyjapan.utils;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Reads the tags a writer types: "#Onsen, solo trip" is onsen and solo trip. */
public final class Tags {

    public static final int MAX_TAGS = 5;
    public static final int MAX_LENGTH = 30;

    private Tags() {
    }

    /** Each tag once, in small letters: only letters, digits, spaces and hyphens, and no accents on Latin letters. */
    public static List<String> parse(String text) {

        if (text == null) {
            return List.of();
        }

        return Arrays.stream(Normalizer.normalize(text, Normalizer.Form.NFKC).split("[,;#\\u3001\\n]+"))
                .map(Tags::clean)
                .filter(tag -> !tag.isEmpty())
                .distinct()
                .toList();
    }

    private static String clean(String tag) {

        return trim(withoutAccents(tag.toLowerCase(Locale.ROOT))
                .replaceAll("[^\\p{L}\\p{M}\\p{N}-]+", " "));
    }

    /** "kyōto" as "kyoto". Only Latin letters: Japanese signs like が would become another sign. */
    public static String withoutAccents(String text) {

        return Normalizer.normalize(Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("(?<=\\p{IsLatin})\\p{Mn}+", ""), Normalizer.Form.NFC);
    }

    /** Not a regular expression: "[ -]+$" needs hours for a tag with a million hyphens in the middle. */
    private static String trim(String tag) {

        int start = 0;
        int end = tag.length();
        while (start < end && isSpaceOrHyphen(tag.charAt(start))) {
            start++;
        }
        while (end > start && isSpaceOrHyphen(tag.charAt(end - 1))) {
            end--;
        }
        return tag.substring(start, end);
    }

    private static boolean isSpaceOrHyphen(char letter) {

        return letter == ' ' || letter == '-';
    }
}
