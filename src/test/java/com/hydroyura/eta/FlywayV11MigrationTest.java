package com.hydroyura.eta;

import com.hydroyura.eta.testsupport.TestPostgres;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Детерминированная проверка Flyway-миграции V11 (issue #149): чаты с legacy-признаком
 * работы от имени другого учителя и ACTIVE-чаты с оставшимися ключами TEACHER_BOUND_KEYS /
 * ADMIN_SESSION_KEYS санируются в {@code ACTIVE} с пустым контекстом; остальные чаты и
 * {@code audit_log} не меняются.
 *
 * <p>Тест использует отдельную БД на разделяемом {@link TestPostgres}: Flyway применяет
 * V1–V10, затем тест вставляет legacy-строки, затем Flyway применяет V11.</p>
 */
class FlywayV11MigrationTest {

    private static final String DB_NAME = "migration_v11_test";

    private static final String MIGRATION = "db/migration/V11__remove_impersonation_context.sql";

    private static final long LEGACY_STUDENT_OPTIONS_CHAT = 1L;

    private static final long LEGACY_SUPPORT_CHAT = 2L;

    private static final long CONTROL_STUDENT_OPTIONS_CHAT = 3L;

    private static final long LEGACY_ACTIVE_TEACHER_BOUND_CHAT = 5L;

    private static final long LEGACY_ACTIVE_EXERCISE_CHAT = 6L;

    private static final long CONTROL_ACTIVE_CHAT = 7L;

    private static final UUID AUDIT_ID = UUID.fromString("00000000-0000-0000-0000-0000000000a1");

    private static final UUID ACTOR_ID = UUID.fromString("00000000-0000-0000-0000-0000000000a2");

    private static final UUID TARGET_ID = UUID.fromString("00000000-0000-0000-0000-0000000000a3");

    private static final UUID TEACHER_B_ID = UUID.fromString("00000000-0000-0000-0000-0000000000b1");

    private static final UUID STUDENT_B_ID = UUID.fromString("00000000-0000-0000-0000-0000000000b2");

    private static final UUID STUDENT_A_ID = UUID.fromString("00000000-0000-0000-0000-0000000000b3");

    private static final UUID THREAD_ID = UUID.fromString("00000000-0000-0000-0000-0000000000b4");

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
        Flyway.configure().dataSource(url, user, password).target("10").load().migrate();

        try (var conn = DriverManager.getConnection(url, user, password);
                var stmt = conn.createStatement()) {
            stmt.execute("INSERT INTO chat (chat_id, state, context, version) VALUES ("
                    + LEGACY_STUDENT_OPTIONS_CHAT + ", 'STUDENT_OPTIONS', "
                    + "'{\"actingTeacherId\":{\"t\":\"string\",\"v\":\"" + TEACHER_B_ID
                    + "\"},\"selectedStudentId\":{\"t\":\"string\",\"v\":\"" + STUDENT_B_ID
                    + "\"},\"selectedStudentName\":{\"t\":\"string\",\"v\":\"Пётр\"}}'::jsonb, 5)");
            stmt.execute("INSERT INTO chat (chat_id, state, context, version) VALUES ("
                    + LEGACY_SUPPORT_CHAT + ", 'SUPPORT', "
                    + "'{\"actingTeacherId\":{\"t\":\"string\",\"v\":\"" + TEACHER_B_ID
                    + "\"},\"supportThreadId\":{\"t\":\"string\",\"v\":\"" + THREAD_ID
                    + "\"}}'::jsonb, 2)");
            stmt.execute("INSERT INTO chat (chat_id, state, context, version) VALUES ("
                    + CONTROL_STUDENT_OPTIONS_CHAT + ", 'STUDENT_OPTIONS', "
                    + "'{\"selectedStudentId\":{\"t\":\"string\",\"v\":\"" + STUDENT_A_ID
                    + "\"},\"selectedStudentName\":{\"t\":\"string\",\"v\":\"Анна\"}}'::jsonb, 7)");
            stmt.execute("INSERT INTO chat (chat_id, state, context, version) VALUES ("
                    + LEGACY_ACTIVE_TEACHER_BOUND_CHAT + ", 'ACTIVE', "
                    + "'{\"selectedStudentId\":{\"t\":\"string\",\"v\":\"" + STUDENT_B_ID
                    + "\"},\"supportThreadId\":{\"t\":\"string\",\"v\":\"" + THREAD_ID
                    + "\"}}'::jsonb, 3)");
            stmt.execute("INSERT INTO chat (chat_id, state, context, version) VALUES ("
                    + LEGACY_ACTIVE_EXERCISE_CHAT + ", 'ACTIVE', "
                    + "'{\"exerciseType\":{\"t\":\"exercise-type\",\"v\":\"MULTIPLE_CHOICE\"}}'::jsonb, 0)");
            stmt.execute("INSERT INTO chat (chat_id, state, context, version) VALUES ("
                    + CONTROL_ACTIVE_CHAT + ", 'ACTIVE', '{}'::jsonb, 0)");
            stmt.execute("INSERT INTO audit_log (id, actor_teacher_id, action, target_type, target_id, created_at, "
                    + "metadata) VALUES ('" + AUDIT_ID + "', '" + ACTOR_ID + "', 'IMPERSONATION_START', 'TEACHER', '"
                    + TARGET_ID + "', TIMESTAMPTZ '2026-01-01 10:00:00+00', NULL)");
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
    void shouldSanitizeLegacyImpersonationChatsToActiveWithEmptyContext() throws SQLException {
        assertChat(LEGACY_STUDENT_OPTIONS_CHAT, "ACTIVE", "{}", 6);
        assertChat(LEGACY_SUPPORT_CHAT, "ACTIVE", "{}", 3);
        assertChat(LEGACY_ACTIVE_TEACHER_BOUND_CHAT, "ACTIVE", "{}", 4);
        assertChat(LEGACY_ACTIVE_EXERCISE_CHAT, "ACTIVE", "{}", 1);
    }

    @Test
    void shouldKeepChatsWithoutLegacyKeysUnchanged() throws SQLException {
        assertChat(CONTROL_STUDENT_OPTIONS_CHAT, "STUDENT_OPTIONS",
                "{\"selectedStudentId\": {\"t\": \"string\", \"v\": \"" + STUDENT_A_ID
                        + "\"}, \"selectedStudentName\": {\"t\": \"string\", \"v\": \"Анна\"}}",
                7);
        assertChat(CONTROL_ACTIVE_CHAT, "ACTIVE", "{}", 0);
    }

    @Test
    void shouldKeepHistoricalAuditRowsUnchanged() throws SQLException {
        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement();
                var rs = stmt.executeQuery("SELECT count(*) FROM audit_log")) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getInt(1)).isEqualTo(1);
        }

        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement();
                var rs = stmt.executeQuery("SELECT actor_teacher_id, action, target_type, target_id "
                        + "FROM audit_log WHERE id = '" + AUDIT_ID + "'")) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getObject("actor_teacher_id")).isEqualTo(ACTOR_ID);
            assertThat(rs.getString("action")).isEqualTo("IMPERSONATION_START");
            assertThat(rs.getString("target_type")).isEqualTo("TEACHER");
            assertThat(rs.getObject("target_id")).isEqualTo(TARGET_ID);
        }
    }

    @Test
    void shouldHaveAppliedV11Migration() throws SQLException {
        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement();
                var rs = stmt.executeQuery(
                        "SELECT count(*) FROM flyway_schema_history WHERE version = '11' AND success = true")) {

            assertThat(rs.next()).isTrue();
            assertThat(rs.getInt(1)).isEqualTo(1);
        }
    }

    @Test
    void shouldBeIdempotentOnRepeatedExecution() throws SQLException,
            IOException {
        int updated;
        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement()) {
            updated = stmt.executeUpdate(v11SqlWithoutComments());
        }

        assertThat(updated).isZero();
        assertChat(LEGACY_STUDENT_OPTIONS_CHAT, "ACTIVE", "{}", 6);
        assertChat(LEGACY_ACTIVE_TEACHER_BOUND_CHAT, "ACTIVE", "{}", 4);
        assertChat(CONTROL_STUDENT_OPTIONS_CHAT, "STUDENT_OPTIONS",
                "{\"selectedStudentId\": {\"t\": \"string\", \"v\": \"" + STUDENT_A_ID
                        + "\"}, \"selectedStudentName\": {\"t\": \"string\", \"v\": \"Анна\"}}",
                7);
    }

    private static String v11SqlWithoutComments() throws IOException {
        var raw = new ClassPathResource(MIGRATION).getContentAsString(StandardCharsets.UTF_8);
        var sql = raw.lines()
                .filter(line -> !line.stripLeading().startsWith("--"))
                .reduce("", (left, right) -> left + "\n" + right)
                .trim();
        return sql.endsWith(";") ? sql.substring(0, sql.length() - 1) : sql;
    }

    private static void assertChat(long chatId, String expectedState, String jsonContext, long expectedVersion)
            throws SQLException {
        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var ps = conn.prepareStatement(
                        "SELECT state, version, context = CAST(? AS jsonb) AS context_matches "
                                + "FROM chat WHERE chat_id = ?")) {
            ps.setString(1, jsonContext);
            ps.setLong(2, chatId);
            try (var rs = ps.executeQuery()) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getString("state")).as("state of chat %d", chatId).isEqualTo(expectedState);
                assertThat(rs.getBoolean("context_matches")).as("context of chat %d", chatId).isTrue();
                assertThat(rs.getLong("version")).as("version of chat %d", chatId).isEqualTo(expectedVersion);
            }
        }
    }

    private static String databaseUrl(String dbName) {
        var adminUrl = TestPostgres.getJdbcUrl();
        var slash = adminUrl.lastIndexOf('/');
        return adminUrl.substring(0, slash + 1) + dbName;
    }
}
