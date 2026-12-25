package com.hydroyura.eta;

import com.hydroyura.eta.testsupport.TestPostgres;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Детерминированная проверка Flyway-миграции V15 (#106): таблица {@code exercise_feedback}
 * (колонки, PK {@code exercise_id}, FK на {@code exercise}, индекс
 * {@code ix_exercise_feedback_rating_rated_at}); существующие строки {@code exercise} не меняются;
 * пустая БД проходит миграцию; повторный {@code migrate} — no-op.
 */
class FlywayV15MigrationTest {

    private static final String DB_NAME = "migration_v15_test";

    private static final String EMPTY_DB_NAME = "migration_v15_empty_test";

    private static final UUID LEGACY_EXERCISE = UUID.fromString("00000000-0000-0000-0000-0000000015a1");

    private static final UUID TEACHER = UUID.fromString("00000000-0000-0000-0000-0000000015b1");

    private static String url;

    private static String emptyUrl;

    @BeforeAll
    static void setUp() throws SQLException {
        var user = TestPostgres.getUsername();
        var password = TestPostgres.getPassword();

        try (var conn = DriverManager.getConnection(TestPostgres.getJdbcUrl(), user, password);
                var stmt = conn.createStatement()) {
            stmt.execute("DROP DATABASE IF EXISTS " + DB_NAME);
            stmt.execute("CREATE DATABASE " + DB_NAME);
            stmt.execute("DROP DATABASE IF EXISTS " + EMPTY_DB_NAME);
            stmt.execute("CREATE DATABASE " + EMPTY_DB_NAME);
        }

        url = databaseUrl(DB_NAME);
        emptyUrl = databaseUrl(EMPTY_DB_NAME);

        Flyway.configure().dataSource(url, user, password).target("14").load().migrate();
        try (var conn = DriverManager.getConnection(url, user, password);
                var stmt = conn.createStatement()) {
            stmt.execute("""
                    INSERT INTO exercise (id, exercise_type, topic, topic_kind, status, content,
                            expected_answers, items, version)
                    VALUES ('%s', 'FILL_IN_THE_BLANK', 'present-simple', 'catalog', 'GENERATED', 'content',
                            '["answer"]'::jsonb, '[]'::jsonb, 0)
                    """.formatted(LEGACY_EXERCISE));
        }

        Flyway.configure().dataSource(url, user, password).load().migrate();
        Flyway.configure().dataSource(emptyUrl, user, password).load().migrate();
    }

    @AfterAll
    static void tearDown() throws SQLException {
        try (var conn = DriverManager.getConnection(TestPostgres.getJdbcUrl(),
                TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement()) {
            stmt.execute("DROP DATABASE IF EXISTS " + DB_NAME);
            stmt.execute("DROP DATABASE IF EXISTS " + EMPTY_DB_NAME);
        }
    }

    @Test
    void shouldCreateExerciseFeedbackTableWithRequiredColumns() throws SQLException {
        for (var dbUrl : new String[]{url,
                emptyUrl}) {
            try (var conn = DriverManager.getConnection(dbUrl, TestPostgres.getUsername(), TestPostgres
                    .getPassword())) {
                try (var ps = conn.prepareStatement("""
                        SELECT column_name, data_type, character_maximum_length, is_nullable
                        FROM information_schema.columns
                        WHERE table_name = 'exercise_feedback'
                        """);
                        var rs = ps.executeQuery()) {
                    var columns = new java.util.HashMap<String, String>();
                    while (rs.next()) {
                        columns.put(rs.getString("column_name"),
                                rs.getString("data_type") + "|" + rs.getString("character_maximum_length") + "|"
                                        + rs.getString("is_nullable"));
                    }
                    assertThat(columns).containsEntry("exercise_id", "uuid|null|NO")
                            .containsEntry("teacher_id", "uuid|null|NO")
                            .containsEntry("rating", "character varying|8|NO")
                            .containsEntry("rated_at", "timestamp with time zone|null|NO")
                            .hasSize(4);
                }
                assertThat(pkColumns(conn)).containsExactly("exercise_id");
                assertThat(fkTarget(conn)).isEqualTo("exercise");
            }
        }
    }

    @Test
    void shouldCreateRatingRatedAtIndex() throws SQLException {
        try (var conn = DriverManager.getConnection(emptyUrl, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement();
                var rs = stmt.executeQuery("""
                        SELECT indexdef FROM pg_indexes
                        WHERE tablename = 'exercise_feedback'
                          AND indexname = 'ix_exercise_feedback_rating_rated_at'
                        """)) {
            assertThat(rs.next()).isTrue();
            var definition = rs.getString(1);
            assertThat(definition).contains("rating").contains("rated_at DESC");
        }
    }

    @Test
    void shouldKeepExistingExerciseRowsAndAllowFeedbackInsert() throws SQLException {
        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement()) {
            try (var rs = stmt.executeQuery(
                    "SELECT topic, content FROM exercise WHERE id = '" + LEGACY_EXERCISE + "'")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getString("topic")).isEqualTo("present-simple");
                assertThat(rs.getString("content")).isEqualTo("content");
            }
            stmt.execute("""
                    INSERT INTO exercise_feedback (exercise_id, teacher_id, rating, rated_at)
                    VALUES ('%s', '%s', 'GOOD', '2026-01-01T10:00:00Z')
                    """.formatted(LEGACY_EXERCISE, TEACHER));
            try (var rs = stmt.executeQuery("SELECT rating FROM exercise_feedback WHERE exercise_id = '"
                    + LEGACY_EXERCISE + "'")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getString("rating")).isEqualTo("GOOD");
            }
        }
    }

    @Test
    void shouldHaveAppliedV15AndRepeatMigrateShouldBeNoOp() throws SQLException {
        for (var dbUrl : new String[]{url,
                emptyUrl}) {
            Flyway.configure().dataSource(dbUrl, TestPostgres.getUsername(), TestPostgres.getPassword()).load()
                    .migrate();
            try (var conn = DriverManager.getConnection(dbUrl, TestPostgres.getUsername(),
                    TestPostgres.getPassword());
                    var stmt = conn.createStatement();
                    var rs = stmt.executeQuery(
                            "SELECT count(*) FROM flyway_schema_history WHERE version = '15' AND success = true")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1)).isEqualTo(1);
            }
        }
    }

    private static java.util.List<String> pkColumns(java.sql.Connection conn) throws SQLException {
        try (var ps = conn.prepareStatement("""
                SELECT kcu.column_name
                FROM information_schema.table_constraints tc
                JOIN information_schema.key_column_usage kcu
                  ON tc.constraint_name = kcu.constraint_name
                WHERE tc.table_name = 'exercise_feedback' AND tc.constraint_type = 'PRIMARY KEY'
                """);
                var rs = ps.executeQuery()) {
            var columns = new java.util.ArrayList<String>();
            while (rs.next()) {
                columns.add(rs.getString(1));
            }
            return columns;
        }
    }

    private static String fkTarget(java.sql.Connection conn) throws SQLException {
        try (var ps = conn.prepareStatement("""
                SELECT ccu.table_name
                FROM information_schema.table_constraints tc
                JOIN information_schema.constraint_column_usage ccu
                  ON tc.constraint_name = ccu.constraint_name
                WHERE tc.table_name = 'exercise_feedback' AND tc.constraint_type = 'FOREIGN KEY'
                """);
                var rs = ps.executeQuery()) {
            assertThat(rs.next()).isTrue();
            return rs.getString(1);
        }
    }

    private static String databaseUrl(String dbName) {
        var adminUrl = TestPostgres.getJdbcUrl();
        var slash = adminUrl.lastIndexOf('/');
        return adminUrl.substring(0, slash + 1) + dbName;
    }
}
