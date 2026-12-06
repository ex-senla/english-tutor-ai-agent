package com.hydroyura.eta;

import com.hydroyura.eta.testsupport.TestPostgres;
import java.sql.DriverManager;
import java.sql.SQLException;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Детерминированная проверка Flyway-миграции V8 (issue #6): строка {@code chat} со
 * {@code state='AWAITING_EXERCISE_ANSWER'} до применения V8 после миграции получает
 * {@code state='STUDENT_OPTIONS'}, поэтому {@code @Enumerated(STRING)} не падает при
 * загрузке сущностей.
 *
 * <p>Тест использует отдельную БД на разделяемом {@link TestPostgres}: Flyway применяет
 * V1–V7, затем тест вставляет legacy-строку, затем Flyway применяет V8.</p>
 */
class FlywayV8MigrationTest {

    private static final String DB_NAME = "migration_v8_test";

    private static final long CHAT_ID = 1L;

    private static String url;

    @BeforeAll
    static void setUp() throws SQLException {
        var user = TestPostgres.getUsername();
        var password = TestPostgres.getPassword();

        try (var conn = DriverManager.getConnection(TestPostgres.getJdbcUrl(), user, password);
                var stmt = conn.createStatement()) {
            stmt.execute("DROP DATABASE IF EXISTS " + DB_NAME);
            stmt.execute("CREATE DATABASE " + DB_NAME);
        }

        url = databaseUrl(DB_NAME);
        Flyway.configure().dataSource(url, user, password).target("7").load().migrate();

        try (var conn = DriverManager.getConnection(url, user, password);
                var stmt = conn.createStatement()) {
            stmt.execute("INSERT INTO chat (chat_id, state, context) VALUES ("
                    + CHAT_ID + ", 'AWAITING_EXERCISE_ANSWER', '{}')");
        }

        Flyway.configure().dataSource(url, user, password).load().migrate();
    }

    @AfterAll
    static void tearDown() throws SQLException {
        try (var conn = DriverManager.getConnection(TestPostgres.getJdbcUrl(),
                TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement()) {
            stmt.execute("DROP DATABASE IF EXISTS " + DB_NAME);
        }
    }

    @Test
    void shouldMigrateLegacyAwaitingExerciseAnswerToStudentOptions() throws SQLException {
        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement();
                var rs = stmt.executeQuery("SELECT state FROM chat WHERE chat_id = " + CHAT_ID)) {

            assertThat(rs.next()).isTrue();
            assertThat(rs.getString("state")).isEqualTo("STUDENT_OPTIONS");
        }
    }

    @Test
    void shouldHaveAppliedV8Migration() throws SQLException {
        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement();
                var rs = stmt.executeQuery(
                        "SELECT count(*) FROM flyway_schema_history WHERE version = '8' AND success = true")) {

            assertThat(rs.next()).isTrue();
            assertThat(rs.getInt(1)).isEqualTo(1);
        }
    }

    private static String databaseUrl(String dbName) {
        var adminUrl = TestPostgres.getJdbcUrl();
        var slash = adminUrl.lastIndexOf('/');
        return adminUrl.substring(0, slash + 1) + dbName;
    }
}
