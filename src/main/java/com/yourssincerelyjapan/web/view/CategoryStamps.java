package com.yourssincerelyjapan.web.view;

import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Map;

/**
 * The postage stamp each category gets on its stories, used from templates as
 * {@code ${@categoryStamps.word(name)}}. Names are the CategoryEnum names, in any case.
 * The colours are in story-card.css, as .stamp-travel and so on.
 *
 * <p>Each stamp carries a complete Japanese word, checked in Jisho and Wiktionary. Don't shorten them to one
 * character: on its own 案 means "plan", 暮 means "dusk", 知 means "wisdom" and 働 is not a word.
 */
@Component("categoryStamps")
public class CategoryStamps {

    /** Shown for a story without a category, or one that has no stamp yet: Nihon, "Japan". */
    static final String DEFAULT_WORD = "日本";

    private static final Map<String, String> WORDS = Map.of(
            "TRAVEL", "旅",       // tabi: travel, a journey
            "CARS", "車",         // kuruma: a car
            "TIPS", "助言",       // jogen: advice, a tip
            "GUIDES", "案内",     // annai: guidance, showing around
            "FOOD", "食べ物",     // tabemono: food
            "LIFE", "暮らし",     // kurashi: (way of) life, living
            "WORK", "仕事");      // shigoto: work, a job

    public String word(String category) {
        return category == null ? DEFAULT_WORD : WORDS.getOrDefault(category.toUpperCase(Locale.ROOT), DEFAULT_WORD);
    }

    /** The CSS class with the stamp's colour. */
    public String cssClass(String category) {
        return category != null && WORDS.containsKey(category.toUpperCase(Locale.ROOT))
                ? "stamp-" + category.toLowerCase(Locale.ROOT)
                : "stamp-default";
    }
}
