package com.yourssincerelyjapan.model.enums;

/** The eight regions people usually divide Japan into, from north to south. */
public enum Region {
    HOKKAIDO("Hokkaido"),
    TOHOKU("Tohoku"),
    KANTO("Kanto"),
    CHUBU("Chubu"),
    KANSAI("Kansai"),
    CHUGOKU("Chugoku"),
    SHIKOKU("Shikoku"),
    KYUSHU_AND_OKINAWA("Kyushu and Okinawa");

    private final String label;

    Region(String label) {
        this.label = label;
    }

    public String getLabel() {
        return this.label;
    }
}
