package com.yourssincerelyjapan.web;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.OutputStream;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;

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

    private static final String PHOTO = "name=\"profilePicture\"; filename=\"a.jpg\"\r\nContent-Type: image/jpeg";

    private HttpResponse<String> send(String part, int size) throws Exception {
        return HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + this.port + "/users/registration"))
                        .header("Accept", "text/html").header("Content-Type", "multipart/form-data; boundary=b")
                        .POST(HttpRequest.BodyPublishers.ofString("--b\r\nContent-Disposition: form-data; " + part
                                + "\r\n\r\n" + "x".repeat(size) + "\r\n--b--\r\n")).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void aPhotoOrTextOverTheLimitGetsAPageThatSaysSo() throws Exception {
        for (final HttpResponse<String> answer : List.of(send(PHOTO, 25 * 1024 * 1024), send("name=\"fullName\"", 3 * 1024 * 1024))) {
            assertThat(answer.statusCode()).isEqualTo(413);
            assertThat(answer.body().strip()).contains("Too big to send", "up to 10 MB", "/css/base").endsWith("</html>");
            assertThat(answer.headers().firstValue("Content-Security-Policy")).isPresent();
            assertThat(answer.headers().firstValue("X-Frame-Options")).contains("DENY");
        }
    }

    /** The rest of a far bigger one isn't read to the end: the connection is cut. */
    @Test
    void aHugeRequestIsCutOff() throws Exception {
        final long size = 200L * 1024 * 1024;
        final byte[] piece = new byte[64 * 1024];
        long sent = 0;
        try (Socket socket = new Socket("localhost", this.port)) {
            final OutputStream out = socket.getOutputStream();
            out.write(("POST /users/registration HTTP/1.1\r\nHost: localhost\r\nContent-Type: multipart/form-data; boundary=b\r\n"
                    + "Content-Length: " + size + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            while (sent < size) {
                out.write(piece);
                sent += piece.length;
            }
        } catch (IOException e) {
            // Cut off, as it should be.
        }
        assertThat(sent).isLessThan(100L * 1024 * 1024);
    }
}
