package com.yourssincerelyjapan.model.enums;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** The 47 prefectures, in the order of the Regions page (templates/japan/regions.html). */
public enum Prefecture {
    HOKKAIDO(Region.HOKKAIDO, "北海道"),

    AOMORI(Region.TOHOKU, "青森"),
    AKITA(Region.TOHOKU, "秋田"),
    IWATE(Region.TOHOKU, "岩手"),
    MIYAGI(Region.TOHOKU, "宮城"),
    YAMAGATA(Region.TOHOKU, "山形"),
    FUKUSHIMA(Region.TOHOKU, "福島"),

    TOKYO(Region.KANTO, "東京"),
    KANAGAWA(Region.KANTO, "神奈川"),
    SAITAMA(Region.KANTO, "埼玉"),
    CHIBA(Region.KANTO, "千葉"),
    IBARAKI(Region.KANTO, "茨城"),
    TOCHIGI(Region.KANTO, "栃木"),
    GUNMA(Region.KANTO, "群馬"),

    NIIGATA(Region.CHUBU, "新潟"),
    TOYAMA(Region.CHUBU, "富山"),
    ISHIKAWA(Region.CHUBU, "石川"),
    FUKUI(Region.CHUBU, "福井"),
    YAMANASHI(Region.CHUBU, "山梨"),
    NAGANO(Region.CHUBU, "長野"),
    GIFU(Region.CHUBU, "岐阜"),
    SHIZUOKA(Region.CHUBU, "静岡"),
    AICHI(Region.CHUBU, "愛知"),

    OSAKA(Region.KANSAI, "大阪"),
    KYOTO(Region.KANSAI, "京都"),
    HYOGO(Region.KANSAI, "兵庫"),
    NARA(Region.KANSAI, "奈良"),
    SHIGA(Region.KANSAI, "滋賀"),
    WAKAYAMA(Region.KANSAI, "和歌山"),
    MIE(Region.KANSAI, "三重"),

    OKAYAMA(Region.CHUGOKU, "岡山"),
    HIROSHIMA(Region.CHUGOKU, "広島"),
    TOTTORI(Region.CHUGOKU, "鳥取"),
    SHIMANE(Region.CHUGOKU, "島根"),
    YAMAGUCHI(Region.CHUGOKU, "山口"),

    TOKUSHIMA(Region.SHIKOKU, "徳島"),
    KAGAWA(Region.SHIKOKU, "香川"),
    EHIME(Region.SHIKOKU, "愛媛"),
    KOCHI(Region.SHIKOKU, "高知"),

    FUKUOKA(Region.KYUSHU_AND_OKINAWA, "福岡"),
    SAGA(Region.KYUSHU_AND_OKINAWA, "佐賀"),
    NAGASAKI(Region.KYUSHU_AND_OKINAWA, "長崎"),
    KUMAMOTO(Region.KYUSHU_AND_OKINAWA, "熊本"),
    OITA(Region.KYUSHU_AND_OKINAWA, "大分"),
    MIYAZAKI(Region.KYUSHU_AND_OKINAWA, "宮崎"),
    KAGOSHIMA(Region.KYUSHU_AND_OKINAWA, "鹿児島"),
    OKINAWA(Region.KYUSHU_AND_OKINAWA, "沖縄");

    private final Region region;
    private final String japanese;

    Prefecture(Region region, String japanese) {
        this.region = region;
        this.japanese = japanese;
    }

    public Region getRegion() {
        return this.region;
    }

    /** The name in Japanese, without the word for prefecture. Each one was checked in Jisho and Wiktionary. */
    public String getJapanese() {
        return this.japanese;
    }

    /** "Kyoto" */
    public String getLabel() {
        return name().charAt(0) + getSlug().substring(1);
    }

    /** For the address of its page: "kyoto". */
    public String getSlug() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** By its name in any case. */
    public static Optional<Prefecture> find(String name) {
        return Arrays.stream(values()).filter(prefecture -> prefecture.name().equalsIgnoreCase(name.strip())).findFirst();
    }
}
