package com.yourssincerelyjapan.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** "?page=2147483647" is "page not found". The database can't count that far, so it would be an error page. */
@Configuration
public class PageNumberLimit implements WebMvcConfigurer {

    static final int HIGHEST_PAGE = 1_000_000;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {

        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {

                final String page = request.getParameter("page");
                if (page == null || !page.matches("\\d{7,10}") || Long.parseLong(page) <= HIGHEST_PAGE) {
                    return true;
                }
                response.sendError(HttpServletResponse.SC_NOT_FOUND);
                return false;
            }
        });
    }
}
