package com.yourssincerelyjapan.db;

import com.yourssincerelyjapan.utils.SecretTokens;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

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

    /** V24 on copies of the tables as they were before it, with rows that are there twice. */
    @Test
    void rowsThatAreThereTwiceAreKeptOnce() throws Exception {

        this.jdbc.execute("CREATE TABLE copy_articles_categories (article_id BIGINT NOT NULL, category_id BIGINT NOT NULL)");
        this.jdbc.execute("CREATE TABLE copy_users_roles (user_id BIGINT NOT NULL, role_id BIGINT NOT NULL)");
        try {
            this.jdbc.execute("INSERT INTO copy_articles_categories VALUES (1, 1), (1, 2), (1, 1), (2, 1), (1, 1)");
            this.jdbc.execute("INSERT INTO copy_users_roles VALUES (1, 1), (1, 2), (1, 2)");

            final String migration = new ClassPathResource("db/migration/V24__category_and_role_once.sql")
                    .getContentAsString(StandardCharsets.UTF_8)
                    .replace("articles_categories", "copy_articles_categories").replace("users_roles", "copy_users_roles");
            new ResourceDatabasePopulator(new ByteArrayResource(migration.getBytes(StandardCharsets.UTF_8)))
                    .execute(this.jdbc.getDataSource());

            assertThat(this.jdbc.queryForList("SELECT CONCAT(article_id, '-', category_id) FROM copy_articles_categories "
                    + "ORDER BY 1", String.class)).containsExactly("1-1", "1-2", "2-1");
            assertThat(this.jdbc.queryForList("SELECT CONCAT(user_id, '-', role_id) FROM copy_users_roles ORDER BY 1",
                    String.class)).containsExactly("1-1", "1-2");
            assertThatExceptionOfType(DuplicateKeyException.class)
                    .isThrownBy(() -> this.jdbc.execute("INSERT INTO copy_users_roles VALUES (1, 1)"));
        } finally {
            this.jdbc.execute("DROP TABLE copy_articles_categories, copy_users_roles");
        }
    }

    /** V25 must hash as SecretTokens does, or the sign-up links already sent stop working. Twice changes nothing more. */
    @Test
    void theCodesOfOldSignUpLinksAreHashedOnce() throws Exception {

        final String code = UUID.randomUUID().toString();
        this.jdbc.execute("CREATE TABLE copy_confirmation (token VARCHAR(255) NOT NULL)");
        try {
            this.jdbc.update("INSERT INTO copy_confirmation VALUES (?)", code);

            final String migration = new ClassPathResource("db/migration/V25__hashed_sign_up_codes.sql")
                    .getContentAsString(StandardCharsets.UTF_8)
                    .replace("users_account_confirmation", "copy_confirmation");
            for (int run = 0; run < 2; run++) {
                new ResourceDatabasePopulator(new ByteArrayResource(migration.getBytes(StandardCharsets.UTF_8)))
                        .execute(this.jdbc.getDataSource());
                assertThat(this.jdbc.queryForObject("SELECT token FROM copy_confirmation", String.class))
                        .isEqualTo(SecretTokens.hash(code));
            }
        } finally {
            this.jdbc.execute("DROP TABLE copy_confirmation");
        }
    }
}
