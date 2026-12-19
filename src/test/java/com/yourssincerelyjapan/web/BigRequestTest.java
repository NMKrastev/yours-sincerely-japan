package com.yourssincerelyjapan.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.filter.FormContentFilter;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

/** A stranger's huge request is turned away before it can fill the memory. Uses the live site's own settings. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BigRequestTest {

    private static final String FORM_SIZE = "server.tomcat.max-http-form-post-size";
    private static final String FORM_CONTENT = "spring.mvc.formcontent.filter.enabled";

    @LocalServerPort private int port;
    @Autowired private ObjectProvider<FormContentFilter> formContentFilter;

    /** The tests have their own application.properties, so take the settings from the real one. */
    @DynamicPropertySource
    static void useTheRealSettings(DynamicPropertyRegistry registry) throws IOException {
        final Properties real = PropertiesLoaderUtils
                .loadProperties(new FileSystemResource("src/main/resources/application.properties"));
        registry.add(FORM_SIZE, () -> real.getProperty(FORM_SIZE, "2MB"));
        registry.add(FORM_CONTENT, () -> real.getProperty(FORM_CONTENT, "true"));
    }

    @Test
    void aFormOverOneMegabyteIsRefused() throws Exception {
        assertThat(send(1_500_000)).isEqualTo(413);
        // Under the limit it gets as far as the missing security code.
        assertThat(send(900_000)).isNotEqualTo(413);
    }

    /** The size limit covers only POST: this filter would read the body of the other kinds whole. */
    @Test
    void nothingReadsTheBodyOfOtherRequestsIntoMemory() {
        assertThat(this.formContentFilter.stream()).isEmpty();
    }

    private int send(int size) throws Exception {
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create("http://localhost:" + this.port + "/contacts"))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString("contactContent=" + "x".repeat(size))).build(),
                HttpResponse.BodyHandlers.discarding()).statusCode();
    }
}
