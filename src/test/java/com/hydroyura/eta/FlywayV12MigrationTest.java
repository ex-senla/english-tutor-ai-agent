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
 * Детерминированная проверка Flyway-миграции V12 (issue #136): существующие строки
 * {@code word_info_translation} получают непустую детерминированную позицию (порядок
 * {@code lower(translation), translation}), PK {@code (word_info_id, translation)} не меняется,
 * колонка {@code position} — {@code INT NOT NULL} без значения по умолчанию.
 *
 * <p>Тест использует отдельные БД на разделяемом {@link TestPostgres}: Flyway применяет V1–V11,
 * затем тест вставляет legacy-строки без колонки позиции, затем Flyway применяет V12.</p>
 */
class FlywayV12MigrationTest {

    private static final String DB_NAME = "migration_v12_test";

    private static final String EMPTY_DB_NAME = "migration_v12_empty_test";

    private static final UUID DICT_ID = UUID.fromString("00000000-0000-0000-0000-0000000000c1");

    private static final UUID WORD_FRUIT_A = UUID.fromString("00000000-0000-0000-0000-0000000000a1");

    private static final UUID WORD_FRUIT_B = UUID.fromString("00000000-0000-0000-0000-0000000000a2");

    private static final UUID WORD_CASE = UUID.fromString("00000000-0000-0000-0000-0000000000a3");

    private static final UUID WORD_SINGLE = UUID.fromString("00000000-0000-0000-0000-0000000000a4");

    private static final UUID WORD_THREE = UUID.fromString("00000000-0000-0000-0000-0000000000a5");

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

        Flyway.configure().dataSource(url, user, password).target("11").load().migrate();
        Flyway.configure().dataSource(emptyUrl, user, password).target("11").load().migrate();

        try (var conn = DriverManager.getConnection(url, user, password);
                var stmt = conn.createStatement()) {
            stmt.execute("INSERT INTO dictionary (id, name) VALUES ('" + DICT_ID + "', 'Dict')");
            insertWord(stmt, WORD_FRUIT_A, "fruit");
            insertWord(stmt, WORD_FRUIT_B, "fruits");
            insertWord(stmt, WORD_CASE, "book");
            insertWord(stmt, WORD_SINGLE, "house");
            insertWord(stmt, WORD_THREE, "volume");

            insertTranslation(stmt, WORD_FRUIT_A, "яблоко");
            insertTranslation(stmt, WORD_FRUIT_A, "фрукт");
            insertTranslation(stmt, WORD_FRUIT_B, "фрукт");
            insertTranslation(stmt, WORD_FRUIT_B, "яблоко");
            insertTranslation(stmt, WORD_CASE, "Книга");
            insertTranslation(stmt, WORD_CASE, "книга");
            insertTranslation(stmt, WORD_SINGLE, "дом");
            insertTranslation(stmt, WORD_THREE, "том");
            insertTranslation(stmt, WORD_THREE, "книга");
            insertTranslation(stmt, WORD_THREE, "повесть");
        }

        legacyRows = fetchAllTranslations(url);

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
        var afterRows = fetchAllTranslations(url);
        assertThat(afterRows).containsExactlyInAnyOrderElementsOf(legacyRows);

        for (var wordId : List.of(WORD_FRUIT_A, WORD_FRUIT_B, WORD_CASE, WORD_SINGLE, WORD_THREE)) {
            var byPosition = translationsOrderedByPosition(wordId);
            var expected = translationsOrderedByLowerAndExact(wordId);
            assertThat(byPosition).as("порядок бэкфилла слова %s", wordId).containsExactlyElementsOf(expected);
            assertThat(byPosition).doesNotHaveDuplicates();
        }

        assertThat(translationsOrderedByPosition(WORD_FRUIT_A)).containsExactly("фрукт", "яблоко");
        assertThat(translationsOrderedByPosition(WORD_FRUIT_B)).containsExactly("фрукт", "яблоко");
        assertThat(translationsOrderedByPosition(WORD_SINGLE)).containsExactly("дом");
        assertThat(translationsOrderedByPosition(WORD_CASE)).contains("Книга", "книга");
        assertThat(translationsOrderedByPosition(WORD_THREE)).contains("книга", "повесть", "том");
    }

    @Test
    void shouldAssignUniqueContiguousPositionsStartingAtZero() throws SQLException {
        assertThat(positions(WORD_FRUIT_A)).containsExactly(0, 1);
        assertThat(positions(WORD_FRUIT_B)).containsExactly(0, 1);
        assertThat(positions(WORD_CASE)).containsExactly(0, 1);
        assertThat(positions(WORD_SINGLE)).containsExactly(0);
        assertThat(positions(WORD_THREE)).containsExactly(0, 1, 2);

        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement();
                var rs = stmt.executeQuery("SELECT count(*) FROM word_info_translation WHERE position IS NULL")) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getInt(1)).isZero();
        }
    }

    @Test
    void shouldHaveV12ColumnMetadataAndUnchangedPrimaryKey() throws SQLException {
        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var ps = conn.prepareStatement(
                        "SELECT data_type, is_nullable FROM information_schema.columns "
                                + "WHERE table_name = 'word_info_translation' AND column_name = 'position'");
                var rs = ps.executeQuery()) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getString("data_type")).isEqualTo("integer");
            assertThat(rs.getString("is_nullable")).isEqualTo("NO");
        }

        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var ps = conn.prepareStatement(
                        "SELECT kcu.column_name FROM information_schema.table_constraints tc "
                                + "JOIN information_schema.key_column_usage kcu "
                                + "ON tc.constraint_name = kcu.constraint_name "
                                + "AND tc.table_schema = kcu.table_schema "
                                + "WHERE tc.table_name = 'word_info_translation' "
                                + "AND tc.constraint_type = 'PRIMARY KEY' "
                                + "ORDER BY kcu.ordinal_position");
                var rs = ps.executeQuery()) {
            var pkColumns = new ArrayList<String>();
            while (rs.next()) {
                pkColumns.add(rs.getString("column_name"));
            }
            assertThat(pkColumns).containsExactly("word_info_id", "translation");
        }
    }

    @Test
    void shouldRejectTranslationInsertWithoutPosition() throws SQLException {
        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement()) {
            assertThat(sqlStateOf(() -> stmt.executeUpdate(
                    "INSERT INTO word_info_translation (word_info_id, translation) VALUES ('"
                            + WORD_SINGLE + "', 'улица')")))
                    .isEqualTo("23502");
        }
    }

    @Test
    void shouldApplyV12ToEmptyTable() throws SQLException {
        try (var conn = DriverManager.getConnection(emptyUrl, TestPostgres.getUsername(), TestPostgres.getPassword());
                var ps = conn.prepareStatement(
                        "SELECT data_type, is_nullable FROM information_schema.columns "
                                + "WHERE table_name = 'word_info_translation' AND column_name = 'position'");
                var rs = ps.executeQuery()) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getString("data_type")).isEqualTo("integer");
            assertThat(rs.getString("is_nullable")).isEqualTo("NO");
        }

        try (var conn = DriverManager.getConnection(emptyUrl, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement();
                var rs = stmt.executeQuery(
                        "SELECT count(*) FROM flyway_schema_history WHERE version = '12' AND success = true")) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getInt(1)).isEqualTo(1);
        }
    }

    @Test
    void shouldHaveAppliedV12Migration() throws SQLException {
        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement();
                var rs = stmt.executeQuery(
                        "SELECT count(*) FROM flyway_schema_history WHERE version = '12' AND success = true")) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getInt(1)).isEqualTo(1);
        }
    }

    private static void insertWord(java.sql.Statement stmt, UUID id, String value) throws SQLException {
        stmt.execute("INSERT INTO word_info (id, dictionary_id, word_value, part_of_speech, "
                + "target_repetitions, current_repetitions, reset_count) VALUES ('" + id + "', '" + DICT_ID
                + "', '" + value + "', 'NOUN', 3, 0, 0)");
    }

    private static void insertTranslation(java.sql.Statement stmt, UUID wordId, String translation)
            throws SQLException {
        stmt.execute("INSERT INTO word_info_translation (word_info_id, translation) VALUES ('" + wordId
                + "', '" + translation + "')");
    }

    private static List<String[]> fetchAllTranslations(String dbUrl) throws SQLException {
        var rows = new ArrayList<String[]>();
        try (var conn = DriverManager.getConnection(dbUrl, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement();
                var rs = stmt.executeQuery(
                        "SELECT word_info_id, translation FROM word_info_translation "
                                + "ORDER BY word_info_id, translation")) {
            while (rs.next()) {
                rows.add(new String[]{rs.getObject("word_info_id").toString(),
                        rs.getString("translation")});
            }
        }
        return rows;
    }

    private static List<String> translationsOrderedByPosition(UUID wordId) throws SQLException {
        return queryStrings(url,
                "SELECT translation FROM word_info_translation WHERE word_info_id = '" + wordId
                        + "' ORDER BY position");
    }

    private static List<String> translationsOrderedByLowerAndExact(UUID wordId) throws SQLException {
        return queryStrings(url,
                "SELECT translation FROM word_info_translation WHERE word_info_id = '" + wordId
                        + "' ORDER BY lower(translation), translation");
    }

    private static List<Integer> positions(UUID wordId) throws SQLException {
        var result = new ArrayList<Integer>();
        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement();
                var rs = stmt.executeQuery(
                        "SELECT position FROM word_info_translation WHERE word_info_id = '" + wordId
                                + "' ORDER BY position")) {
            while (rs.next()) {
                result.add(rs.getInt(1));
            }
        }
        return result;
    }

    private static List<String> queryStrings(String dbUrl, String sql) throws SQLException {
        var result = new ArrayList<String>();
        try (var conn = DriverManager.getConnection(dbUrl, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement();
                var rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                result.add(rs.getString(1));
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
