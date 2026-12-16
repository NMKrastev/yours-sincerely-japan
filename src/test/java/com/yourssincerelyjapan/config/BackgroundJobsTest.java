package com.yourssincerelyjapan.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.task.TaskSchedulingAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** One stuck job or outside service must not stop the rest, above all the prepared stories. */
class BackgroundJobsTest {

    @Test
    @Timeout(20)
    void aServiceThatNeverAnswersIsGivenUp() throws IOException {
        // Connections are accepted (by the system), but nobody ever answers.
        try (ServerSocket silent = new ServerSocket(0, 5, InetAddress.getLoopbackAddress())) {
            assertGivenUp(silent.getLocalPort());
        }
    }

    @Test
    @Timeout(20)
    void aServiceThatStopsHalfwayIsGivenUp() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 5, InetAddress.getLoopbackAddress())) {
            final Thread answering = Thread.ofVirtual().start(() -> {
                try {
                    final Socket call = server.accept();
                    final OutputStream out = call.getOutputStream();
                    out.write("HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 100\r\n\r\nhalf".getBytes());
                    out.flush();
                } catch (IOException ignored) {
                    // The test is over.
                }
            });
            assertGivenUp(server.getLocalPort());
            answering.join();
        }
    }

    private static void assertGivenUp(int port) {

        final RestClient client = ApplicationConfiguration.withTimeouts(RestClient.builder(), Duration.ofSeconds(1), Duration.ofSeconds(1));

        assertThatThrownBy(() -> client.get().uri("http://localhost:" + port).retrieve().body(String.class))
                .isInstanceOf(RestClientException.class);
    }

    @Test
    @Timeout(30)
    void aStuckJobDoesNotStopTheOthers() throws IOException {
        // The live settings: the tests have an application.properties of their own.
        final String threads = PropertiesLoaderUtils.loadProperties(new FileSystemResource("src/main/resources/application.properties"))
                .getProperty("spring.task.scheduling.pool.size");

        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(TaskSchedulingAutoConfiguration.class))
                .withUserConfiguration(Jobs.class)
                .withPropertyValues("spring.task.scheduling.pool.size=" + threads)
                .run(context -> {
                    final Jobs jobs = context.getBean(Jobs.class);
                    try {
                        assertThat(jobs.stuck.await(5, TimeUnit.SECONDS)).isTrue();
                        assertThat(jobs.otherRan.await(5, TimeUnit.SECONDS)).isTrue();
                    } finally {
                        jobs.release.countDown();
                    }
                });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableScheduling
    static class Jobs {

        final CountDownLatch stuck = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final CountDownLatch otherRan = new CountDownLatch(1);

        @Scheduled(fixedRate = 60_000)
        void hangs() throws InterruptedException {
            this.stuck.countDown();
            this.release.await();
        }

        @Scheduled(initialDelay = 300, fixedRate = 60_000)
        void other() {
            this.otherRan.countDown();
        }
    }
}
