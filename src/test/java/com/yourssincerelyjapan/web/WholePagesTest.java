package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pages reach a first-time visitor whole. A form far down a page needs a session for its CSRF token, and a session
 * can't start once part of the page is sent: the page then stopped in the middle. Only a real server shows this.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class WholePagesTest {

    private static final String SETTING = "spring.thymeleaf.servlet.produce-partial-output-while-processing";

    @LocalServerPort private int port;
    @Autowired private ArticleRepository articleRepository;
    @Autowired private UserRepository userRepository;

    /** The tests have their own application.properties, so take the setting from the real one. */
    @DynamicPropertySource
    static void useTheRealSetting(DynamicPropertyRegistry registry) throws IOException {
        String value = PropertiesLoaderUtils
                .loadProperties(new FileSystemResource("src/main/resources/application.properties"))
                .getProperty(SETTING, "true");
        registry.add(SETTING, () -> value);
        final String tracking = PropertiesLoaderUtils
                .loadProperties(new FileSystemResource("src/main/resources/application.properties"))
                .getProperty(TRACKING, "");
        if (!tracking.isBlank()) {
            registry.add(TRACKING, () -> tracking);
        }
    }

    private static final String TRACKING = "server.servlet.session.tracking-modes";

    /** A first-time visitor on an error page gets its styles: no link may carry the session in its address. */
    @Test
    void errorPagesKeepTheSessionOutOfTheirLinks() throws Exception {
        // A form without its security code.
        final HttpResponse<String> form = firstVisit("/contacts", "POST");
        assertThat(form.statusCode()).isEqualTo(403);
        // A session did start, so the links had the chance to carry it.
        assertThat(form.headers().allValues("Set-Cookie")).anyMatch(cookie -> cookie.startsWith("JSESSIONID="));
        assertThat(form.body()).contains("/css/base").doesNotContain("jsessionid");

        final HttpResponse<String> missing = firstVisit("/no-such-page", "GET");
        assertThat(missing.statusCode()).isEqualTo(404);
        assertThat(missing.body()).contains("Return to sender", "/css/base").doesNotContain("jsessionid");
        // Nothing about a page they couldn't open is kept for them.
        assertThat(missing.headers().allValues("Set-Cookie")).noneMatch(cookie -> cookie.startsWith("JSESSIONID="));
    }

    private HttpResponse<String> firstVisit(String path, String method) throws Exception {
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create("http://localhost:" + this.port + path))
                .header("Accept", "text/html").method(method, HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void theReportPageHasItsForm() throws Exception {
        User writer = this.userRepository.save(User.builder().fullName("Writer")
                .email("whole-pages-" + UUID.randomUUID() + "@test.bg").password("unused").enabled(true)
                .roles(new ArrayList<>()).createdOn(LocalDateTime.now()).build());
        // Each quote mark takes six characters in HTML: enough to fill the server's buffer (8 KB) before the form.
        Article story = this.articleRepository.save(Article.builder().title("\"".repeat(50))
                .content("\"".repeat(500)).createdOn(LocalDateTime.now()).user(writer)
                .categories(new ArrayList<>()).pictures(new ArrayList<>()).comments(new ArrayList<>()).build());
        try {
            assertThat(open("/report/story/" + story.getId()))
                    .contains("name=\"_csrf\"", "Send report").endsWith("</html>");
        } finally {
            this.articleRepository.delete(story);
            this.userRepository.delete(writer);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"/", "/users/login", "/users/registration", "/contacts", "/search"})
    void publicPagesAreWhole(String path) throws Exception {
        assertThat(open(path)).endsWith("</html>");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/about", "/contacts", "/house-rules", "/privacy-policy", "/dreams", "/places", "/tags",
            "/japan/news", "/users/login", "/users/registration", "/users/password/forgot"})
    void theTitleOfAPageIsItsHeading(String path) throws Exception {
        final String page = open(path);
        final String heading = page.replaceAll("(?s).*?<h1[^>]*>(.*?)</h1>.*", "$1").strip();

        assertThat(page).contains("<title>" + heading + " ·");
    }

    private String open(String path) throws Exception {
        HttpResponse<String> response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + this.port + path)).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body().strip();
    }
}
