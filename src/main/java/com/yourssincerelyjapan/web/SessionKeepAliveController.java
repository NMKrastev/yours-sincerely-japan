package com.yourssincerelyjapan.web;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Keeps a page's forms usable while somebody writes for a long time (static/js/keepWriting.js calls it).
 * The session ends after 30 minutes without a request, and the form's security code with it, so a long story edit
 * or comment used to be refused when sent. Asking here keeps the session going, or starts a new one (signed in again
 * by the "keep me signed in" cookie, if there is one), and gives the page the security code that now applies.
 */
@RestController
public class SessionKeepAliveController {

    public static final String PATH = "/session/keep";

    @GetMapping(PATH)
    public ResponseEntity<Map<String, Object>> keep(CsrfToken csrfToken, @AuthenticationPrincipal UserDetails member) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Map.of("token", csrfToken.getToken(), "signedIn", member != null));
    }
}
