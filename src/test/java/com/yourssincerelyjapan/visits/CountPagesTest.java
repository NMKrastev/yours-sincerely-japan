package com.yourssincerelyjapan.visits;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.ModelAndView;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class CountPagesTest {

    @Test
    void aPageStillOpensWhenItCannotBeCounted() {

        final VisitCounter broken = mock(VisitCounter.class);
        doThrow(new IllegalStateException("Can't count")).when(broken).countHome(any());
        final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/");
        request.addHeader("User-Agent", "Mozilla/5.0 Firefox/145.0");
        request.addHeader("Accept-Language", "en");
        request.addHeader("Sec-Fetch-Dest", "document");
        request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/");

        assertThatCode(() -> new CountPages(broken).postHandle(request, new MockHttpServletResponse(), this,
                new ModelAndView("index"))).doesNotThrowAnyException();
        verify(broken).countHome(request);
    }
}
