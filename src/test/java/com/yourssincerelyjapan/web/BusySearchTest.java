package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.service.ArticleService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.ModelAndView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Many searches at the same time. */
@SpringBootTest
@AutoConfigureMockMvc
class BusySearchTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private SearchController controller;

    @Test
    @Timeout(60)
    void onlyAFewRunAtOnceAndWhenTooManyWaitTheNextIsAnsweredAtOnce() throws Exception {
        final ArticleService stories = mock(ArticleService.class);
        final SearchController search = new SearchController(stories, 500);
        final CountDownLatch finish = new CountDownLatch(1);
        final AtomicInteger running = new AtomicInteger();
        final AtomicInteger most = new AtomicInteger();
        when(stories.search(anyString(), any())).thenAnswer(call -> {
            most.accumulateAndGet(running.incrementAndGet(), Math::max);
            finish.await();
            running.decrementAndGet();
            return Page.empty();
        });

        try (var visitors = Executors.newCachedThreadPool()) {
            final List<Future<ModelAndView>> answers = new ArrayList<>();
            for (int i = 0; i < 60; i++) {
                answers.add(visitors.submit(() -> search.search("kyoto", 0)));
            }
            // Those that found the line full, and those that waited their few seconds.
            long refused = 0;
            while (refused < 60 - SearchController.AT_A_TIME) {
                Thread.sleep(50);
                refused = answers.stream().filter(Future::isDone).count();
            }
            finish.countDown();
            int found = 0;
            for (Future<ModelAndView> answer : answers) {
                final ModelAndView page = answer.get();
                if (page.getStatus() == null) {
                    found++;
                } else {
                    assertThat(page.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                }
            }
            assertThat(found).isEqualTo(SearchController.AT_A_TIME);
        }
        assertThat(most.get()).isEqualTo(SearchController.AT_A_TIME);
        // Everyone gave their turn back.
        assertThat(search.search("kyoto", 0).getStatus()).isNull();
    }

    @Test
    void aSearchThatFailsGivesItsTurnBack() throws Exception {
        final ArticleService stories = mock(ArticleService.class);
        final SearchController search = new SearchController(stories, 500);
        when(stories.search(anyString(), any())).thenThrow(new IllegalStateException("broken"));

        for (int i = 0; i < SearchController.AT_A_TIME + 1; i++) {
            assertThatThrownBy(() -> search.search("kyoto", 0)).hasMessage("broken");
        }
    }

    @Test
    void theVisitorIsAskedToTryAgain() throws Exception {
        final Semaphore turns = (Semaphore) ReflectionTestUtils.getField(this.controller, "turns");
        turns.acquire(SearchController.AT_A_TIME);
        try {
            this.mockMvc.perform(get("/search").param("q", "kyoto"))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(content().string(containsString("Many people are searching right now.")))
                    .andExpect(content().string(not(containsString("Nothing found"))));
            // Also on a later page: it isn't sent on to the first, which would search again at once.
            this.mockMvc.perform(get("/search").param("q", "kyoto").param("page", "3"))
                    .andExpect(status().isServiceUnavailable());
            // The search page itself, without words, doesn't need a turn.
            this.mockMvc.perform(get("/search")).andExpect(status().isOk())
                    .andExpect(content().string(not(containsString("Many people"))));
        } finally {
            turns.release(SearchController.AT_A_TIME);
        }
    }
}
