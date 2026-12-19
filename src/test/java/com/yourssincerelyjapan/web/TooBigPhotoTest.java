package com.yourssincerelyjapan.web;

import org.junit.jupiter.api.Test;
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

import static org.assertj.core.api.Assertions.assertThat;

/** Only a real server refuses a form that is too big. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TooBigPhotoTest {

    private static final String SWALLOW = "server.tomcat.max-swallow-size";

    @LocalServerPort private int port;

    /** The tests have their own application.properties, so take the setting from the real one. */
    @DynamicPropertySource
    static void useTheRealSetting(DynamicPropertyRegistry registry) throws IOException {
        final String value = PropertiesLoaderUtils
                .loadProperties(new FileSystemResource("src/main/resources/application.properties"))
                .getProperty(SWALLOW, "2MB");
        registry.add(SWALLOW, () -> value);
    }

    @Test
    void aPhotoOverTheLimitGetsAPageThatSaysSo() throws Exception {
        final String start = "--b\r\nContent-Disposition: form-data; name=\"profilePicture\"; filename=\"a.jpg\"\r\n"
                + "Content-Type: image/jpeg\r\n\r\n";
        final HttpResponse<String> answer = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + this.port + "/users/registration"))
                        .header("Accept", "text/html").header("Content-Type", "multipart/form-data; boundary=b")
                        .POST(HttpRequest.BodyPublishers.ofString(start + "x".repeat(25 * 1024 * 1024) + "\r\n--b--\r\n")).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(answer.statusCode()).isEqualTo(413);
        assertThat(answer.body().strip()).contains("Too big to send", "up to 10 MB", "/css/base").endsWith("</html>");
    }
}
