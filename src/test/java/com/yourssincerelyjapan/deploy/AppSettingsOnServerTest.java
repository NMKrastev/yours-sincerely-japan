package com.yourssincerelyjapan.deploy;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * On the server the app gets only the settings listed under "app: environment" in deploy/docker-compose.yml,
 * not the whole .env, so it never sees the database's root password. Every setting the app reads must be listed
 * there, or the live site would quietly run without it.
 */
class AppSettingsOnServerTest {

    private static final Pattern SETTING = Pattern.compile("\\$\\{([A-Z][A-Z0-9_]*)");

    @Test
    void everySettingTheAppReadsReachesItOnTheServer() throws Exception {
        final String properties = Files.readString(Path.of("src/main/resources/application.properties"));
        final String app = appService(Files.readString(Path.of("deploy/docker-compose.yml")));

        final Set<String> read = new TreeSet<>();
        final Matcher matcher = SETTING.matcher(properties);
        while (matcher.find()) {
            read.add(matcher.group(1));
        }

        assertThat(read).isNotEmpty();
        for (String setting : read) {
            assertThat(app).as(setting).containsPattern("(?m)^\\s+" + setting + ":");
        }
    }

    @Test
    void theAppNeverGetsTheWholeEnvFileOrTheRootPassword() throws Exception {
        final String app = appService(Files.readString(Path.of("deploy/docker-compose.yml")));

        assertThat(app).doesNotContain("env_file").doesNotContain("MYSQL_ROOT_PASSWORD");
    }

    /** The lines of the "app:" service, up to the next service. */
    private static String appService(String compose) {
        final int start = compose.indexOf("\n  app:\n");
        final int end = compose.indexOf("\n  caddy:\n", start);
        assertThat(start).isPositive();
        assertThat(end).isGreaterThan(start);
        return compose.substring(start, end);
    }
}
