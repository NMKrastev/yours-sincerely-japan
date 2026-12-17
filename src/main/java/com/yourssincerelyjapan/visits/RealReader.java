package com.yourssincerelyjapan.visits;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;

import java.util.regex.Pattern;

/**
 * Tells a person opening a page from search engines, link previews and other programs. Programs that pretend to be a
 * browser well enough still count, so the numbers can be a little too high.
 */
final class RealReader {

    /** "Cubot" is a make of phone. */
    private static final Pattern PROGRAM = Pattern.compile(
            "(?<!cu)bot|crawl|spider|slurp|preview|externalhit|externalagent|facebookcatalog|headless|lighthouse|monitor",
            Pattern.CASE_INSENSITIVE);

    private RealReader() {
    }

    static boolean opens(HttpServletRequest request) {

        final String browser = request.getHeader(HttpHeaders.USER_AGENT);

        return "GET".equals(request.getMethod())
                && browser != null && browser.startsWith("Mozilla/") && !PROGRAM.matcher(browser).find()
                // Every browser says which languages its owner reads; most programs don't.
                && request.getHeader(HttpHeaders.ACCEPT_LANGUAGE) != null
                // The page is loaded in the background, for "Save" and "I want to go" (inPlace.js).
                && isPageItself(request.getHeader("Sec-Fetch-Dest"))
                // The browser loads a page ahead, in case somebody opens it.
                && !isAhead(request.getHeader("Sec-Purpose")) && !isAhead(request.getHeader("Purpose"));
    }

    /** Older browsers don't say. */
    private static boolean isPageItself(String destination) {
        return destination == null || destination.equals("document");
    }

    private static boolean isAhead(String purpose) {
        return purpose != null && purpose.contains("prefetch");
    }
}
