package com.hydroyura.eta;

import com.hydroyura.eta.testsupport.TestPostgres;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Детерминированная проверка Flyway-миграции V13 (issue #138): существующие строки
 * {@code lesson_word_info} получают непустую детерминированную позицию (порядок
 * {@code lower(word_value), word_value, word_info_id}; битые ссылки — в конце по
 * {@code word_info_id}), PK {@code (lesson_id, word_info_id)} не меняется, колонка
 * {@code position} — {@code INT NOT NULL} без значения по умолчанию.
 *
 * <p>Тест использует отдельные БД на разделяемом {@link TestPostgres}: Flyway применяет V1–V12,
 * затем тест вставляет legacy-строки без колонки позиции, затем Flyway применяет V13.</p>
 */
class FlywayV13MigrationTest {

    private static final String DB_NAME = "migration_v13_test";

    private static final String EMPTY_DB_NAME = "migration_v13_empty_test";

    private static final UUID DICT_ID = UUID.fromString("00000000-0000-0000-0000-0000000000c1");

    private static final UUID STUDENT_ID = UUID.fromString("00000000-0000-0000-0000-0000000000b1");

    private static final UUID WORD_HOUSE = UUID.fromString("00000000-0000-0000-0000-0000000000a1");

    private static final UUID WORD_BOOK = UUID.fromString("00000000-0000-0000-0000-0000000000a2");

    private static final UUID WORD_APPLE = UUID.fromString("00000000-0000-0000-0000-0000000000a3");

    private static final UUID WORD_ZEBRA = UUID.fromString("00000000-0000-0000-0000-0000000000a4");

    private static final UUID MISSING_LOW = UUID.fromString("00000000-0000-0000-0000-0000000000f1");

    private static final UUID MISSING_HIGH = UUID.fromString("00000000-0000-0000-0000-0000000000f2");

    private static final UUID LESSON_HOUSE_BOOK_1 = UUID.fromString("00000000-0000-0000-0000-000000000101");

    private static final UUID LESSON_HOUSE_BOOK_2 = UUID.fromString("00000000-0000-0000-0000-000000000102");

    private static final UUID LESSON_SINGLE = UUID.fromString("00000000-0000-0000-0000-000000000103");

    private static final UUID LESSON_MISSING_MIXED = UUID.fromString("00000000-0000-0000-0000-000000000104");

    private static final UUID LESSON_ZEBRA_APPLE = UUID.fromString("00000000-0000-0000-0000-000000000105");

    private static String url;

    private static String emptyUrl;

    private static List<String[]> legacyRows;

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

        Flyway.configure().dataSource(url, user, password).target("12").load().migrate();
        Flyway.configure().dataSource(emptyUrl, user, password).target("12").load().migrate();

        try (var conn = DriverManager.getConnection(url, user, password);
                var stmt = conn.createStatement()) {
            stmt.execute("INSERT INTO dictionary (id, name) VALUES ('" + DICT_ID + "', 'Dict')");
            insertWord(stmt, WORD_HOUSE, "house");
            insertWord(stmt, WORD_BOOK, "book");
            insertWord(stmt, WORD_APPLE, "apple");
            insertWord(stmt, WORD_ZEBRA, "zebra");

            stmt.execute("INSERT INTO student (id, dictionary_id, name, cefr_level) VALUES ('"
                    + STUDENT_ID + "', '" + DICT_ID + "', 'Анна', 'B1')");

            insertLesson(stmt, LESSON_HOUSE_BOOK_1);
            insertLesson(stmt, LESSON_HOUSE_BOOK_2);
            insertLesson(stmt, LESSON_SINGLE);
            insertLesson(stmt, LESSON_MISSING_MIXED);
            insertLesson(stmt, LESSON_ZEBRA_APPLE);

            insertLessonWord(stmt, LESSON_HOUSE_BOOK_1, WORD_HOUSE);
            insertLessonWord(stmt, LESSON_HOUSE_BOOK_1, WORD_BOOK);

            insertLessonWord(stmt, LESSON_HOUSE_BOOK_2, WORD_BOOK);
            insertLessonWord(stmt, LESSON_HOUSE_BOOK_2, WORD_HOUSE);

            insertLessonWord(stmt, LESSON_SINGLE, WORD_APPLE);

            insertLessonWord(stmt, LESSON_MISSING_MIXED, MISSING_HIGH);
            insertLessonWord(stmt, LESSON_MISSING_MIXED, WORD_APPLE);
            insertLessonWord(stmt, LESSON_MISSING_MIXED, MISSING_LOW);

            insertLessonWord(stmt, LESSON_ZEBRA_APPLE, WORD_ZEBRA);
            insertLessonWord(stmt, LESSON_ZEBRA_APPLE, WORD_APPLE);
        }

        legacyRows = fetchAllLessonWords(url);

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
    void shouldPreserveAllRowsAndAssignDeterministicBackfillOrder() throws SQLException {
        var afterRows = fetchAllLessonWords(url);
        assertThat(afterRows).containsExactlyInAnyOrderElementsOf(legacyRows);

        assertThat(wordsOrderedByPosition(LESSON_HOUSE_BOOK_1)).containsExactly(WORD_BOOK, WORD_HOUSE);
        assertThat(wordsOrderedByPosition(LESSON_HOUSE_BOOK_2)).containsExactly(WORD_BOOK, WORD_HOUSE);
        assertThat(wordsOrderedByPosition(LESSON_SINGLE)).containsExactly(WORD_APPLE);
        assertThat(wordsOrderedByPosition(LESSON_ZEBRA_APPLE)).containsExactly(WORD_APPLE, WORD_ZEBRA);
        assertThat(wordsOrderedByPosition(LESSON_MISSING_MIXED))
                .containsExactly(WORD_APPLE, MISSING_LOW, MISSING_HIGH);
    }

    @Test
    void shouldAssignUniqueContiguousPositionsStartingAtZero() throws SQLException {
        assertThat(positions(LESSON_HOUSE_BOOK_1)).containsExactly(0, 1);
        assertThat(positions(LESSON_HOUSE_BOOK_2)).containsExactly(0, 1);
        assertThat(positions(LESSON_SINGLE)).containsExactly(0);
        assertThat(positions(LESSON_ZEBRA_APPLE)).containsExactly(0, 1);
        assertThat(positions(LESSON_MISSING_MIXED)).containsExactly(0, 1, 2);

        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement();
                var rs = stmt.executeQuery("SELECT count(*) FROM lesson_word_info WHERE position IS NULL")) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getInt(1)).isZero();
        }
    }

    @Test
    void shouldHaveV13ColumnMetadataAndUnchangedPrimaryKey() throws SQLException {
        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var ps = conn.prepareStatement(
                        "SELECT data_type, is_nullable, column_default FROM information_schema.columns "
                                + "WHERE table_name = 'lesson_word_info' AND column_name = 'position'");
                var rs = ps.executeQuery()) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getString("data_type")).isEqualTo("integer");
            assertThat(rs.getString("is_nullable")).isEqualTo("NO");
            assertThat(rs.getString("column_default")).isNull();
        }

        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var ps = conn.prepareStatement(
                        "SELECT kcu.column_name FROM information_schema.table_constraints tc "
                                + "JOIN information_schema.key_column_usage kcu "
                                + "ON tc.constraint_name = kcu.constraint_name "
                                + "AND tc.table_schema = kcu.table_schema "
                                + "WHERE tc.table_name = 'lesson_word_info' "
                                + "AND tc.constraint_type = 'PRIMARY KEY' "
                                + "ORDER BY kcu.ordinal_position");
                var rs = ps.executeQuery()) {
            var pkColumns = new ArrayList<String>();
            while (rs.next()) {
                pkColumns.add(rs.getString("column_name"));
            }
            assertThat(pkColumns).containsExactly("lesson_id", "word_info_id");
        }
    }

    @Test
    void shouldRejectLessonWordInsertWithoutPosition() throws SQLException {
        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement()) {
            assertThat(sqlStateOf(() -> stmt.executeUpdate(
                    "INSERT INTO lesson_word_info (lesson_id, word_info_id) VALUES ('"
                            + LESSON_SINGLE + "', '" + UUID.randomUUID() + "')")))
                    .isEqualTo("23502");
        }
    }

    @Test
    void shouldApplyV13ToEmptyDatabase() throws SQLException {
        try (var conn = DriverManager.getConnection(emptyUrl, TestPostgres.getUsername(), TestPostgres.getPassword());
                var ps = conn.prepareStatement(
                        "SELECT data_type, is_nullable, column_default FROM information_schema.columns "
                                + "WHERE table_name = 'lesson_word_info' AND column_name = 'position'");
                var rs = ps.executeQuery()) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getString("data_type")).isEqualTo("integer");
            assertThat(rs.getString("is_nullable")).isEqualTo("NO");
            assertThat(rs.getString("column_default")).isNull();
        }

        try (var conn = DriverManager.getConnection(emptyUrl, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement();
                var rs = stmt.executeQuery(
                        "SELECT count(*) FROM flyway_schema_history WHERE version = '13' AND success = true")) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getInt(1)).isEqualTo(1);
        }
    }

    @Test
    void shouldHaveAppliedV13Migration() throws SQLException {
        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement();
                var rs = stmt.executeQuery(
                        "SELECT count(*) FROM flyway_schema_history WHERE version = '13' AND success = true")) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getInt(1)).isEqualTo(1);
        }
    }

    private static void insertWord(java.sql.Statement stmt, UUID id, String value) throws SQLException {
        stmt.execute("INSERT INTO word_info (id, dictionary_id, word_value, part_of_speech, "
                + "target_repetitions, current_repetitions, reset_count) VALUES ('" + id + "', '" + DICT_ID
                + "', '" + value + "', 'NOUN', 3, 0, 0)");
    }

    private static void insertLesson(java.sql.Statement stmt, UUID id) throws SQLException {
        stmt.execute("INSERT INTO lesson (id, student_id, name, status, started_at, ended_at) VALUES ('"
                + id + "', '" + STUDENT_ID + "', 'Lesson', 'ENDED', "
                + "'2026-01-01T10:00:00Z', '2026-01-01T10:30:00Z')");
    }

    private static void insertLessonWord(java.sql.Statement stmt, UUID lessonId, UUID wordId) throws SQLException {
        stmt.execute("INSERT INTO lesson_word_info (lesson_id, word_info_id) VALUES ('" + lessonId
                + "', '" + wordId + "')");
    }

    private static List<String[]> fetchAllLessonWords(String dbUrl) throws SQLException {
        var rows = new ArrayList<String[]>();
        try (var conn = DriverManager.getConnection(dbUrl, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement();
                var rs = stmt.executeQuery(
                        "SELECT lesson_id, word_info_id FROM lesson_word_info "
                                + "ORDER BY lesson_id, word_info_id")) {
            while (rs.next()) {
                rows.add(new String[]{rs.getObject("lesson_id").toString(),
                        rs.getObject("word_info_id").toString()});
            }
        }
        return rows;
    }

    private static List<UUID> wordsOrderedByPosition(UUID lessonId) throws SQLException {
        var result = new ArrayList<UUID>();
        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement();
                var rs = stmt.executeQuery(
                        "SELECT word_info_id FROM lesson_word_info WHERE lesson_id = '" + lessonId
                                + "' ORDER BY position")) {
            while (rs.next()) {
                result.add(rs.getObject(1, UUID.class));
            }
        }
        return result;
    }

    private static List<Integer> positions(UUID lessonId) throws SQLException {
        var result = new ArrayList<Integer>();
        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement();
                var rs = stmt.executeQuery(
                        "SELECT position FROM lesson_word_info WHERE lesson_id = '" + lessonId
                                + "' ORDER BY position")) {
            while (rs.next()) {
                result.add(rs.getInt(1));
            }
        }
        return result;
    }

    private static String sqlStateOf(SqlAction action) {
        try {
            action.run();
            return null;
        } catch (SQLException e) {
            return e.getSQLState();
        }
    }

    @FunctionalInterface
    private interface SqlAction {

        void run() throws SQLException;
    }

    private static String databaseUrl(String dbName) {
        var adminUrl = TestPostgres.getJdbcUrl();
        var slash = adminUrl.lastIndexOf('/');
        return adminUrl.substring(0, slash + 1) + dbName;
    }
}
