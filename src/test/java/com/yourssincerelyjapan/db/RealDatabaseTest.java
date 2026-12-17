package com.yourssincerelyjapan.db;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/** The run on MySQL (see application-mysql.properties) must really be on MySQL, built by our migrations. */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "SPRING_PROFILES_ACTIVE", matches = "mysql")
class RealDatabaseTest {

    @Autowired private JdbcTemplate jdbc;

    @Test
    void theTestsRunOnTheDatabaseOfTheLiveSite() throws Exception {

        assertThat(this.jdbc.queryForObject("SELECT VERSION()", String.class)).startsWith("8.4.");

        final int migrations = new PathMatchingResourcePatternResolver()
                .getResources("classpath:db/migration/V*.sql").length;
        assertThat(this.jdbc.queryForObject("SELECT COUNT(*) FROM flyway_schema_history WHERE success = 1",
                Integer.class)).isEqualTo(migrations);
    }
}
