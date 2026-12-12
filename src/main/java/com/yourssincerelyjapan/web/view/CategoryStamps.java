package com.yourssincerelyjapan.web.view;

import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Map;

/**
 * The postage stamp each category gets on its stories, used from templates as
 * {@code ${@categoryStamps.kanji(name)}}. Names are the CategoryEnum names, in any case.
 * The colours are in story-card.css, as .stamp-travel and so on.
 */
@Component("categoryStamps")
public class CategoryStamps {

    /** Shown for a story without a category, or one that has no stamp yet: "Japan". */
    static final String DEFAULT_KANJI = "日本";

    private static final Map<String, String> KANJI = Map.of(
            "TRAVEL", "旅",   // journey
            "CARS", "車",     // car
            "TIPS", "知",     // know
            "GUIDES", "案",   // as in annai, guidance
            "FOOD", "食",     // food
            "LIFE", "暮",     // as in kurashi, daily life
            "WORK", "働");    // work

    public String kanji(String category) {
        return category == null ? DEFAULT_KANJI : KANJI.getOrDefault(category.toUpperCase(Locale.ROOT), DEFAULT_KANJI);
    }

    /** The CSS class with the stamp's colour. */
    public String cssClass(String category) {
        return category != null && KANJI.containsKey(category.toUpperCase(Locale.ROOT))
                ? "stamp-" + category.toLowerCase(Locale.ROOT)
                : "stamp-default";
    }
}
