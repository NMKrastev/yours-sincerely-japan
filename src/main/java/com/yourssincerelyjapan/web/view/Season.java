package com.yourssincerelyjapan.web.view;

import com.yourssincerelyjapan.model.enums.Prefecture;

import java.time.LocalDate;
import java.time.Month;
import java.time.ZoneId;
import java.util.Locale;

/**
 * What the home page shows in each season: its postcard, and a first line to start writing from.
 * The winter, spring and summer photos are free to use without conditions (CC0, Wikimedia Commons:
 * "Fuji Kawaguchi 452", "Hirosaki castle nishibori", "Wajima Shiroyone Senmaida Rice Terraces").
 */
public enum Season {

    WINTER(Prefecture.YAMANASHI, "Mount Fuji, twice. Yamanashi, winter",
            "Snow-capped Mount Fuji mirrored in a still lake at sunrise", "The best thing you ate on a cold day"),
    SPRING(Prefecture.AOMORI, "Everything is pink. Hirosaki, spring",
            "Cherry trees in full bloom along the water, with small rowing boats", "Where you saw the cherry blossom"),
    SUMMER(Prefecture.ISHIKAWA, "Rice fields by the sea. Ishikawa, summer",
            "Green rice terraces running down to a calm sea at dusk", "A summer night you still remember"),
    AUTUMN(Prefecture.KYOTO, "Wish you were here. Kyoto, autumn",
            "A pagoda above Kyoto at dusk, with red autumn trees", "The reddest leaves you ever saw");

    private static final ZoneId JAPAN = ZoneId.of("Asia/Tokyo");

    private final Prefecture place;
    private final String words;
    private final String photoText;
    private final String firstLine;

    Season(Prefecture place, String words, String photoText, String firstLine) {
        this.place = place;
        this.words = words;
        this.photoText = photoText;
        this.firstLine = firstLine;
    }

    /** The season in Japan today. */
    public static Season now() {
        return of(LocalDate.now(JAPAN).getMonth());
    }

    /** Winter is December to February, and the others follow, three months each. */
    static Season of(Month month) {
        return values()[month.getValue() % 12 / 3];
    }

    public Prefecture getPlace() {
        return this.place;
    }

    /** What is written on the postcard. */
    public String getWords() {
        return this.words;
    }

    public String getPhoto() {
        return "/images/postcard-" + name().toLowerCase(Locale.ROOT) + ".jpg";
    }

    /** Describes the photo for those who can't see it. */
    public String getPhotoText() {
        return this.photoText;
    }

    public String getFirstLine() {
        return this.firstLine;
    }
}
