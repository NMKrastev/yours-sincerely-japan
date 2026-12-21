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

        if (page == null || !"GET".equals(request.getMethod()) || request.getParameter("page") == null
                || page.getViewName() == null || page.getViewName().startsWith("redirect:")) {
            return;
        }
        for (final Object value : page.getModel().values()) {
            if (value instanceof Page<?> list && list.getNumber() > 0 && list.getNumber() >= list.getTotalPages()) {
                page.clear();
                page.setViewName("redirect:" + lastPage(request, list.getTotalPages()));
                return;
            }
        }
    }

    /** The same address with the last page, or without a page number when the list is empty. */
    private static String lastPage(HttpServletRequest request, int pages) {

        final UriComponentsBuilder address = UriComponentsBuilder.fromPath(request.getRequestURI())
                .query(request.getQueryString());
        return (pages == 0 ? address.replaceQueryParam("page") : address.replaceQueryParam("page", pages - 1))
                .build().toUriString();
    }
}
