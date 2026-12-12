package com.yourssincerelyjapan.model.enums;

import java.util.Locale;

/** What can be reported. */
public enum ReportedType {
    STORY,
    COMMENT,
    DREAM;

    /** As it is written in addresses and in sentences: story, comment or dream. */
    public String word() {

        return this.name().toLowerCase(Locale.ROOT);
    }

    public static ReportedType of(String word) {

        return valueOf(word.toUpperCase(Locale.ROOT));
    }
}
