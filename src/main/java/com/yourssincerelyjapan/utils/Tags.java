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

        final String plain = Normalizer.normalize(tag.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("(?<=\\p{IsLatin})\\p{Mn}+", "");

        return Normalizer.normalize(plain, Normalizer.Form.NFC)
                .replaceAll("[^\\p{L}\\p{M}\\p{N}-]+", " ")
                .replaceAll("^[ -]+|[ -]+$", "");
    }
}
