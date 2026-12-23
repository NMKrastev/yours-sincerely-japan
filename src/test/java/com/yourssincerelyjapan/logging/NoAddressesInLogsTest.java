package com.yourssincerelyjapan.logging;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.assertj.core.api.Assertions.assertThat;

/** Through the site's real log settings (logback-spring.xml): whoever writes an address, it comes out masked. */
@SpringBootTest
@ExtendWith(OutputCaptureExtension.class)
class NoAddressesInLogsTest {

    @Test
    void addressesAreMaskedInMessagesAndInTheDetailsOfErrors(CapturedOutput log) {

        LoggerFactory.getLogger("org.hibernate.example").error("Duplicate entry 'yuki.t+1@example.com' for key 'uk_users_email'",
                new IllegalStateException("Not sent", new RuntimeException("550 <mai@mail.example.co.jp>: unknown")));

        assertThat(log.getAll()).contains("Duplicate entry '***@example.com' for key 'uk_users_email'")
                .contains("550 <***@mail.example.co.jp>: unknown").contains("at com.yourssincerelyjapan.logging")
                .doesNotContain("yuki.t").doesNotContain("mai@").contains(" ERROR ");
    }

    @Test
    void onlyAddressesAreMasked() {

        assertThat(EmailMask.mask("a@b.bg, (o'brien@x.com) \"юки@пример.бг\"")).isEqualTo("***@b.bg, (***@x.com) \"***@пример.бг\"");
        assertThat(EmailMask.mask("\"yuki\"@b.bg yuki@[10.0.0.1]")).isEqualTo("***@b.bg ***@[10.0.0.1]");
        for (String same : new String[]{"com.example.Foo@1a2b3c", "jdbc:mysql://db:3306/x", "@Transactional", "user @ home", ""}) {
            assertThat(EmailMask.mask(same)).isEqualTo(same);
        }
        assertThat(EmailMask.mask(null)).isNull();
    }

    @Test
    void aVeryLongTextIsSearchedQuickly() {

        final String text = "a".repeat(200_000) + "@" + "b.".repeat(100_000);
        // Usually 1 to 3 seconds on GitHub's computers. Without the limit of 64 letters the search fails on such a text.
        org.junit.jupiter.api.Assertions.assertTimeout(java.time.Duration.ofSeconds(10), () -> EmailMask.mask(text));
    }
}
