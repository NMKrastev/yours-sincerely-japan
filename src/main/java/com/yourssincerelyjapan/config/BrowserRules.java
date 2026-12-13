package com.yourssincerelyjapan.config;

/**
 * What the browser may do on our pages, sent with every answer. If harmful code ever got into a page, the browser
 * would refuse to run it.
 * <p>
 * A new outside script, style, font or frame has to be added here, or the browser blocks it. Code goes into files in
 * static/js: scripts and style attributes written inside a page are blocked too.
 */
final class BrowserRules {

    static final String CONTENT_SECURITY_POLICY = String.join("; ",
            "default-src 'self'",
            // Whole paths, because these sites also serve other people's scripts
            "script-src 'self' https://cdn.jsdelivr.net/npm/bootstrap@5.3.2/ https://www.google.com/recaptcha/"
                    + " https://www.gstatic.com/recaptcha/",
            "style-src 'self' https://fonts.googleapis.com https://use.fontawesome.com/releases/v6.4.2/",
            "font-src 'self' https://fonts.gstatic.com https://use.fontawesome.com/releases/v6.4.2/",
            // News photos come from many news sites; data: is for Bootstrap's icons, blob: for photos being added
            "img-src 'self' https: data: blob:",
            "connect-src 'self' https://www.google.com/recaptcha/",
            "frame-src https://www.google.com/recaptcha/",
            "form-action 'self'",
            "base-uri 'none'",
            "object-src 'none'",
            "frame-ancestors 'none'");

    /** The site uses none of these, so nothing on a page may ask for them. */
    static final String PERMISSIONS_POLICY = "camera=(), microphone=(), geolocation=(), payment=(), usb=()";

    private BrowserRules() {
    }
}
