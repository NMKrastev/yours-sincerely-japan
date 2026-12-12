package com.yourssincerelyjapan.model.enums;

/** Why something was reported. The names are stored in the database; the labels are shown on the site. */
public enum ReportReason {

    UNKIND("Insults, hate or harassment"),
    PRIVACY("Somebody's private information, or a photo without their permission"),
    COPIED("Text or photos copied from somebody else"),
    SPAM("Spam or advertising"),
    HARMFUL("Illegal, dangerous or sexual content"),
    OTHER("Something else");

    private final String label;

    ReportReason(String label) {
        this.label = label;
    }

    public String getLabel() {
        return this.label;
    }
}
