package com.hydroyura.eta;

import com.hydroyura.eta.testsupport.TestPostgres;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Детерминированная проверка Flyway-миграции V17 (issue #102): колонка {@code word_info.next_review_at}
 * ({@code DATE NOT NULL} без DEFAULT), бэкфилл существующих строк по лестнице интервалов от UTC-даты
 * миграции, пустая таблица и отсутствие потери данных.
 *
 * <p>База ожидания берётся из строки с {@code current_repetitions = 0} (детерминизм на границе
 * UTC-полуночи, D3/F6), а не из отдельного вычисления текущей даты в тесте.</p>
 */
class FlywayV17MigrationTest {

    private static final String DB_NAME = "migration_v17_test";

    private static final String EMPTY_DB_NAME = "migration_v17_empty_test";

    private static final UUID DICT_ID = UUID.fromString("00000000-0000-0000-0000-0000000017c1");

    private static final UUID WORD_0 = UUID.fromString("00000000-0000-0000-0000-0000000017a0");

    private static final UUID WORD_1 = UUID.fromString("00000000-0000-0000-0000-0000000017a1");

    private static final UUID WORD_2 = UUID.fromString("00000000-0000-0000-0000-0000000017a2");

    private static final UUID WORD_3 = UUID.fromString("00000000-0000-0000-0000-0000000017a3");

    private static final UUID WORD_4 = UUID.fromString("00000000-0000-0000-0000-0000000017a4");

    private static final UUID WORD_5 = UUID.fromString("00000000-0000-0000-0000-0000000017a5");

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

        Flyway.configure().dataSource(url, user, password).target("16").load().migrate();
        Flyway.configure().dataSource(emptyUrl, user, password).target("16").load().migrate();

        try (var conn = DriverManager.getConnection(url, user, password);
                var stmt = conn.createStatement()) {
            stmt.execute("INSERT INTO dictionary (id, name) VALUES ('" + DICT_ID + "', 'Dict')");
            insertWord(stmt, WORD_0, "zero", 0);
            insertWord(stmt, WORD_1, "one", 1);
            insertWord(stmt, WORD_2, "two", 2);
            insertWord(stmt, WORD_3, "three", 3);
            insertWord(stmt, WORD_4, "four", 4);
            insertWord(stmt, WORD_5, "five", 5);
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
    void shouldHaveDateNotNullColumnWithoutDefaultOnBothDatabases() throws SQLException {
        for (var dbUrl : new String[]{url,
                emptyUrl}) {
            try (var conn = DriverManager.getConnection(dbUrl, TestPostgres.getUsername(),
                    TestPostgres.getPassword());
                    var ps = conn.prepareStatement(
                            "SELECT data_type, is_nullable, column_default FROM information_schema.columns "
                                    + "WHERE table_name = 'word_info' AND column_name = 'next_review_at'");
                    var rs = ps.executeQuery()) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getString("data_type")).isEqualTo("date");
                assertThat(rs.getString("is_nullable")).isEqualTo("NO");
                assertThat(rs.getString("column_default")).isNull();
            }
        }
    }

    @Test
    void shouldBackfillExistingRowsByIntervalLadderFromMigrationDate() throws SQLException {
        var base = dueDate(WORD_0);
        assertThat(dueDate(WORD_1)).isEqualTo(base.plusDays(1));
        assertThat(dueDate(WORD_2)).isEqualTo(base.plusDays(3));
        assertThat(dueDate(WORD_3)).isEqualTo(base.plusDays(7));
        assertThat(dueDate(WORD_4)).isEqualTo(base.plusDays(14));
        assertThat(dueDate(WORD_5)).isEqualTo(base.plusDays(30));
    }

    @Test
    void shouldKeepRowsAndOtherColumnsOnExistingDatabase() throws SQLException {
        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement();
                var rs = stmt.executeQuery("""
                        SELECT word_value, current_repetitions, reset_count, target_repetitions
                        FROM word_info ORDER BY word_value
                        """)) {
            var rows = 0;
            while (rs.next()) {
                rows++;
                var value = rs.getString("word_value");
                assertThat(rs.getInt("current_repetitions")).isEqualTo(repetitionsOf(value));
                assertThat(rs.getInt("reset_count")).isZero();
                assertThat(rs.getInt("target_repetitions")).isEqualTo(3);
            }
            assertThat(rows).isEqualTo(6);
        }
    }

    @Test
    void shouldRejectInsertWithoutNextReviewAt() throws SQLException {
        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement()) {
            var id = UUID.randomUUID();
            try {
                stmt.executeUpdate("""
                        INSERT INTO word_info (id, dictionary_id, word_value, part_of_speech,
                                target_repetitions, current_repetitions, reset_count, created_at)
                        VALUES ('%s', '%s', 'legacy', 'NOUN', 3, 0, 0, now())
                        """.formatted(id, DICT_ID));
                throw new AssertionError("NULL next_review_at must be rejected");
            } catch (SQLException e) {
                assertThat(e.getSQLState()).isEqualTo("23502");
            }
        }
    }

    @Test
    void shouldApplyV17OnceOnBothDatabases() throws SQLException {
        for (var dbUrl : new String[]{url,
                emptyUrl}) {
            Flyway.configure().dataSource(dbUrl, TestPostgres.getUsername(), TestPostgres.getPassword()).load()
                    .migrate();
            try (var conn = DriverManager.getConnection(dbUrl, TestPostgres.getUsername(),
                    TestPostgres.getPassword());
                    var stmt = conn.createStatement();
                    var rs = stmt.executeQuery(
                            "SELECT count(*) FROM flyway_schema_history WHERE version = '17' AND success = true")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1)).isEqualTo(1);
            }
        }
    }

    private static int repetitionsOf(String value) {
        return switch (value) {
            case "zero" -> 0;
            case "one" -> 1;
            case "two" -> 2;
            case "three" -> 3;
            case "four" -> 4;
            case "five" -> 5;
            default -> throw new IllegalArgumentException(value);
        };
    }

    private static void insertWord(Statement stmt, UUID id, String value, int currentRepetitions)
            throws SQLException {
        stmt.execute("INSERT INTO word_info (id, dictionary_id, word_value, part_of_speech, "
                + "target_repetitions, current_repetitions, reset_count, created_at) VALUES ('" + id + "', '"
                + DICT_ID + "', '" + value + "', 'NOUN', 3, " + currentRepetitions + ", 0, "
                + "'2026-01-01T10:00:00Z')");
    }

    private static LocalDate dueDate(UUID wordId) throws SQLException {
        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement();
                var rs = stmt.executeQuery(
                        "SELECT next_review_at FROM word_info WHERE id = '" + wordId + "'")) {
            assertThat(rs.next()).isTrue();
            return rs.getObject(1, LocalDate.class);
        }
    }

    private static String databaseUrl(String dbName) {
        var adminUrl = TestPostgres.getJdbcUrl();
        var slash = adminUrl.lastIndexOf('/');
        return adminUrl.substring(0, slash + 1) + dbName;
    }
}
