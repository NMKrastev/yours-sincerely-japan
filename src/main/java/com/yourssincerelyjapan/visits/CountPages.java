package com.yourssincerelyjapan.visits;

import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.NumberUtils;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.Map;

/**
 * Counts every page people open. Not pictures, the feed or other files, pages that don't exist, forms being sent,
 * or anything admins open: looking after the site isn't visiting it.
 */
@Configuration
public class CountPages implements WebMvcConfigurer, HandlerInterceptor {

    private static final Logger LOGGER = LoggerFactory.getLogger(CountPages.class);
    private static final String HOME = "/";
    private static final String STORY = "/articles/single-article/{id}";

    private final VisitCounter visitCounter;

    public CountPages(VisitCounter visitCounter) {
        this.visitCounter = visitCounter;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this);
    }

    @Override
    public void postHandle(HttpServletRequest request, HttpServletResponse response, Object handler, ModelAndView page) {

        if (page == null || page.getViewName() == null || page.getViewName().startsWith("redirect:")
                || response.getStatus() != HttpServletResponse.SC_OK
                || request.isUserInRole(UserRoleEnum.ADMIN.name()) || !RealReader.opens(request)) {
            return;
        }
        try {
            count(request);
        } catch (RuntimeException e) {
            // The page matters more than its count.
            LOGGER.warn("Could not count a visit", e);
        }
    }

    private void count(HttpServletRequest request) {

        final Object address = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);

        if (STORY.equals(address)) {
            final Map<?, ?> parts = (Map<?, ?>) request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
            // Read as Spring reads it for the story page, which also opens "36 " (a link copied with a space).
            this.visitCounter.countStory(NumberUtils.parseNumber((String) parts.get("id"), Long.class), request);
        } else if (HOME.equals(address)) {
            this.visitCounter.countHome(request);
        } else {
            this.visitCounter.countOther(request);
        }
    }
}
