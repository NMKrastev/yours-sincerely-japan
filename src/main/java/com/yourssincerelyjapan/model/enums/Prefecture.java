package com.yourssincerelyjapan.model.enums;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** The 47 prefectures, in the order of the Regions page (templates/japan/regions.html). */
public enum Prefecture {
    HOKKAIDO(Region.HOKKAIDO),

    AOMORI(Region.TOHOKU),
    AKITA(Region.TOHOKU),
    IWATE(Region.TOHOKU),
    MIYAGI(Region.TOHOKU),
    YAMAGATA(Region.TOHOKU),
    FUKUSHIMA(Region.TOHOKU),

    TOKYO(Region.KANTO),
    KANAGAWA(Region.KANTO),
    SAITAMA(Region.KANTO),
    CHIBA(Region.KANTO),
    IBARAKI(Region.KANTO),
    TOCHIGI(Region.KANTO),
    GUNMA(Region.KANTO),

    NIIGATA(Region.CHUBU),
    TOYAMA(Region.CHUBU),
    ISHIKAWA(Region.CHUBU),
    FUKUI(Region.CHUBU),
    YAMANASHI(Region.CHUBU),
    NAGANO(Region.CHUBU),
    GIFU(Region.CHUBU),
    SHIZUOKA(Region.CHUBU),
    AICHI(Region.CHUBU),

    OSAKA(Region.KANSAI),
    KYOTO(Region.KANSAI),
    HYOGO(Region.KANSAI),
    NARA(Region.KANSAI),
    SHIGA(Region.KANSAI),
    WAKAYAMA(Region.KANSAI),
    MIE(Region.KANSAI),

    OKAYAMA(Region.CHUGOKU),
    HIROSHIMA(Region.CHUGOKU),
    TOTTORI(Region.CHUGOKU),
    SHIMANE(Region.CHUGOKU),
    YAMAGUCHI(Region.CHUGOKU),

    TOKUSHIMA(Region.SHIKOKU),
    KAGAWA(Region.SHIKOKU),
    EHIME(Region.SHIKOKU),
    KOCHI(Region.SHIKOKU),

    FUKUOKA(Region.KYUSHU_AND_OKINAWA),
    SAGA(Region.KYUSHU_AND_OKINAWA),
    NAGASAKI(Region.KYUSHU_AND_OKINAWA),
    KUMAMOTO(Region.KYUSHU_AND_OKINAWA),
    OITA(Region.KYUSHU_AND_OKINAWA),
    MIYAZAKI(Region.KYUSHU_AND_OKINAWA),
    KAGOSHIMA(Region.KYUSHU_AND_OKINAWA),
    OKINAWA(Region.KYUSHU_AND_OKINAWA);

    private final Region region;

    Prefecture(Region region) {
        this.region = region;
    }

    public Region getRegion() {
        return this.region;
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
