package com.yourssincerelyjapan.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Page;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;

/**
 * A page number past the end of a list, from an old link or a typed address, goes to the last page there is. Otherwise
 * the list would look empty, with "No stories yet" under it. The page number is counted from 0, as in every list here.
 */
@Configuration
public class PastTheLastPage implements WebMvcConfigurer, HandlerInterceptor {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // After the visit count in the list, so it runs first afterwards: a page that is sent on isn't counted.
        registry.addInterceptor(this).order(1);
    }

    @Override
    public void postHandle(HttpServletRequest request, HttpServletResponse response, Object handler, ModelAndView page) {

        // Only an ordinary page: a "busy, try again" page stays as it is, so the browser doesn't search again at once.
        if (page == null || !("GET".equals(request.getMethod()) || "HEAD".equals(request.getMethod()))
                || request.getParameter("page") == null
                || (page.getStatus() != null && !page.getStatus().is2xxSuccessful())
                || page.getViewName() == null || page.getViewName().startsWith("redirect:")) {
            return;
        }
        // The address is sent back to the browser, so it must stay on this site.
        final String path = request.getRequestURI();
        if (!path.startsWith("/") || path.startsWith("//") || path.contains("\\")) {
            return;
        }
        for (final Object value : page.getModel().values()) {
            if (value instanceof Page<?> list && list.getNumber() > 0 && list.getNumber() >= list.getTotalPages()) {
                page.clear();
                page.setViewName("redirect:" + lastPage(request, path, list.getTotalPages()));
                return;
            }
        }
    }

    /**
     * The same address with the last page, or without a page number when the list is empty. Built from the decoded
     * parameters, so a page number written in another way (pa%67e) is replaced too and the browser isn't sent round.
     */
    private static String lastPage(HttpServletRequest request, String path, int pages) {

        final UriComponentsBuilder address = UriComponentsBuilder.fromPath(path);
        request.getParameterMap().forEach((name, values) -> {
            if (!"page".equals(name)) {
                for (final String value : values) {
                    address.queryParam(encode(name), encode(value));
                }
            }
        });
        if (pages > 0) {
            address.queryParam("page", pages - 1);
        }
        return address.build(true).toUriString();
    }

    /** A "+" is written out too: Tomcat reads it as a space, so a search for "c++" would come back as "c  ". */
    private static String encode(String text) {
        return UriUtils.encodeQueryParam(text, StandardCharsets.UTF_8).replace("+", "%2B");
    }
}
