package com.yourssincerelyjapan.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Where a reader continues after signing in: the story, dream or member's page they came from.
 * <p>
 * The sign-in link of such a page carries its address, and the sign-in form sends it along. Anybody can write such a
 * link, so only these pages of the site are accepted, letter for letter; everything else leads to the home page.
 */
@Component("signInReturn")
public class SignInReturn {

    /** The name of the parameter in the link and the form. */
    public static final String PARAMETER = "from";

    private static final Pattern PAGES = Pattern.compile(
            "(/articles/single-article/[0-9]{1,18}|/dreams(/[0-9]{1,18})?|/members/[0-9]{1,18})([?]page=[0-9]{1,6})?"
                    + "|/members/[0-9]{1,18}/stamps");

    /** The page, if it is one a sign-in may lead to. */
    public static Optional<String> page(String from) {

        return Optional.ofNullable(from).filter(page -> PAGES.matcher(page).matches());
    }

    /** The sign-in link for the page being shown. */
    public String link() {

        final String here = RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? addressOf(attributes.getRequest()) : null;
        return "/users/login" + page(here).map(page -> "?" + PARAMETER + "=" + page).orElse("");
    }

    /** With the page number of a long list. On the sign-in page itself: the page it already leads back to. */
    private static String addressOf(HttpServletRequest request) {

        final String path = request.getRequestURI().substring(request.getContextPath().length());
        if (path.equals("/users/login") || path.equals("/users/login-error")) {
            return request.getParameter(PARAMETER);
        }
        final String withNumber = path + "?page=" + request.getParameter("page");
        return page(withNumber).orElse(path);
    }
}
