package com.hydroyura.eta;

import com.hydroyura.eta.testsupport.TestPostgres;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Детерминированная проверка Flyway-миграции V16 (issue #104): {@code word_info.created_at}
 * ({@code NOT NULL} без DEFAULT), бэкфилл {@code MIN(lesson.started_at)} / момент миграции,
 * append-only журнал {@code word_info_status_event} с одним событием на слово, индексы,
 * отказ NULL на вставке/обновлении, пустая БД и повторный migrate.
 */
class FlywayV16MigrationTest {

    private static final String DB_NAME = "migration_v16_test";

    private static final String EMPTY_DB_NAME = "migration_v16_empty_test";

    private static final UUID DICT_ID = UUID.fromString("00000000-0000-0000-0000-0000000016c1");

    private static final UUID STUDENT_ID = UUID.fromString("00000000-0000-0000-0000-0000000016b1");

    private static final UUID WORD_HOUSE = UUID.fromString("00000000-0000-0000-0000-0000000016a1");

    private static final UUID WORD_BOOK = UUID.fromString("00000000-0000-0000-0000-0000000016a2");

    private static final UUID WORD_APPLE = UUID.fromString("00000000-0000-0000-0000-0000000016a3");

    private static final UUID WORD_RUN = UUID.fromString("00000000-0000-0000-0000-0000000016a4");

    private static final UUID LESSON_ACTIVE = UUID.fromString("00000000-0000-0000-0000-000000001601");

    private static final UUID LESSON_ENDED_HOUSE = UUID.fromString("00000000-0000-0000-0000-000000001602");

    private static final UUID LESSON_BOOK = UUID.fromString("00000000-0000-0000-0000-000000001603");

    private static final UUID LESSON_RUN = UUID.fromString("00000000-0000-0000-0000-000000001604");

    private static final UUID LEGACY_EXERCISE = UUID.fromString("00000000-0000-0000-0000-000000001605");

    private static final UUID LEGACY_TEACHER = UUID.fromString("00000000-0000-0000-0000-000000001606");

    private static final Instant STUDY_STARTED = Instant.parse("2026-01-01T10:00:00Z");

    private static final Instant ENDED_HOUSE_STARTED = Instant.parse("2026-01-03T10:00:00Z");

    private static final Instant BOOK_STARTED = Instant.parse("2026-01-05T09:00:00Z");

    private static final Instant RUN_STARTED = Instant.parse("2026-01-06T10:00:00Z");

    private static String url;

    private static String emptyUrl;

    private static Instant migrationStart;

    private static Instant migrationEnd;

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

        Flyway.configure().dataSource(url, user, password).target("15").load().migrate();
        Flyway.configure().dataSource(emptyUrl, user, password).target("15").load().migrate();

        try (var conn = DriverManager.getConnection(url, user, password);
                var stmt = conn.createStatement()) {
            stmt.execute("INSERT INTO dictionary (id, name) VALUES ('" + DICT_ID + "', 'Dict')");
            insertWord(stmt, WORD_HOUSE, "house", "NOUN", 3, 1);
            insertWord(stmt, WORD_BOOK, "book", "NOUN", 3, 3);
            insertWord(stmt, WORD_APPLE, "apple", "NOUN", 3, 0);
            insertWord(stmt, WORD_RUN, "run", "VERB", 3, 0);

            stmt.execute("INSERT INTO student (id, dictionary_id, name, cefr_level) VALUES ('"
                    + STUDENT_ID + "', '" + DICT_ID + "', 'Анна', 'B1')");

            insertLesson(stmt, LESSON_ACTIVE, "ACTIVE", STUDY_STARTED, null);
            insertLesson(stmt, LESSON_ENDED_HOUSE, "ENDED", ENDED_HOUSE_STARTED,
                    ENDED_HOUSE_STARTED.plusSeconds(1800));
            insertLesson(stmt, LESSON_BOOK, "ENDED", BOOK_STARTED, BOOK_STARTED.plusSeconds(1800));
            insertLesson(stmt, LESSON_RUN, "ENDED", RUN_STARTED, RUN_STARTED.plusSeconds(1800));

            insertLessonWord(stmt, LESSON_ACTIVE, WORD_HOUSE, 0);
            insertLessonWord(stmt, LESSON_ENDED_HOUSE, WORD_HOUSE, 0);
            insertLessonWord(stmt, LESSON_BOOK, WORD_BOOK, 0);
            insertLessonWord(stmt, LESSON_RUN, WORD_RUN, 0);

            stmt.execute("""
                    INSERT INTO exercise (id, exercise_type, topic, topic_kind, status, content,
                            expected_answers, items, version)
                    VALUES ('%s', 'FILL_IN_THE_BLANK', 'present-simple', 'catalog', 'GENERATED', 'content',
                            '["answer"]'::jsonb, '[]'::jsonb, 0)
                    """.formatted(LEGACY_EXERCISE));
            stmt.execute("INSERT INTO exercise_feedback (exercise_id, teacher_id, rating, rated_at) VALUES ('"
                    + LEGACY_EXERCISE + "', '" + LEGACY_TEACHER + "', 'GOOD', '2026-01-01T10:00:00Z')");
        }

        migrationStart = Instant.now();
        Flyway.configure().dataSource(url, user, password).load().migrate();
        Flyway.configure().dataSource(emptyUrl, user, password).load().migrate();
        migrationEnd = Instant.now();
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
    void shouldBackfillCreatedAtFromEarliestLessonOrMigrationMoment() throws SQLException {
        assertThat(createdAt(url, WORD_HOUSE)).isEqualTo(STUDY_STARTED);
        assertThat(createdAt(url, WORD_BOOK)).isEqualTo(BOOK_STARTED);
        assertThat(createdAt(url, WORD_RUN)).isEqualTo(RUN_STARTED);
        assertThat(createdAt(url, WORD_APPLE))
                .isBetween(migrationStart.minusSeconds(5), migrationEnd.plusSeconds(5));
    }

    @Test
    void shouldBackfillExactlyOneEventPerWordWithCurrentStatusAndCreatedAt() throws SQLException {
        var events = eventsByWord(url);
        assertThat(events).hasSize(4);
        assertThat(events.get(WORD_HOUSE)).isEqualTo("IN_PROGRESS|" + STUDY_STARTED);
        assertThat(events.get(WORD_BOOK)).isEqualTo("LEARNED|" + BOOK_STARTED);
        assertThat(events.get(WORD_RUN)).isEqualTo("NEW|" + RUN_STARTED);
        assertThat(events.get(WORD_APPLE)).startsWith("NEW|");
    }

    @Test
    void shouldHaveColumnMetadataAndJournalIndexes() throws SQLException {
        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword())) {
            try (var ps = conn.prepareStatement(
                    "SELECT data_type, is_nullable, column_default FROM information_schema.columns "
                            + "WHERE table_name = 'word_info' AND column_name = 'created_at'");
                    var rs = ps.executeQuery()) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getString("data_type")).isEqualTo("timestamp with time zone");
                assertThat(rs.getString("is_nullable")).isEqualTo("NO");
                assertThat(rs.getString("column_default")).isNull();
            }
            try (var ps = conn.prepareStatement("""
                    SELECT column_name, data_type, character_maximum_length, is_nullable
                    FROM information_schema.columns
                    WHERE table_name = 'word_info_status_event'
                    """);
                    var rs = ps.executeQuery()) {
                var columns = new HashMap<String, String>();
                while (rs.next()) {
                    columns.put(rs.getString("column_name"),
                            rs.getString("data_type") + "|" + rs.getString("character_maximum_length") + "|"
                                    + rs.getString("is_nullable"));
                }
                assertThat(columns)
                        .containsEntry("word_info_id", "uuid|null|NO")
                        .containsEntry("status", "character varying|16|NO")
                        .containsEntry("occurred_at", "timestamp with time zone|null|NO");
            }
            try (var ps = conn.prepareStatement("""
                    SELECT ccu.table_name
                    FROM information_schema.table_constraints tc
                    JOIN information_schema.constraint_column_usage ccu
                      ON tc.constraint_name = ccu.constraint_name
                    WHERE tc.table_name = 'word_info_status_event' AND tc.constraint_type = 'FOREIGN KEY'
                    """);
                    var rs = ps.executeQuery()) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getString(1)).isEqualTo("word_info");
            }
            try (var ps = conn.prepareStatement(
                    "SELECT indexname FROM pg_indexes WHERE tablename = 'word_info_status_event'");
                    var rs = ps.executeQuery()) {
                var indexes = new java.util.ArrayList<String>();
                while (rs.next()) {
                    indexes.add(rs.getString(1));
                }
                assertThat(indexes).contains("ix_word_info_status_event_word_time",
                        "ix_word_info_status_event_occurred_at");
            }
        }
    }

    @Test
    void shouldRejectNullOrMissingRequiredFieldsOnInsert() throws SQLException {
        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement()) {
            var wordId = UUID.randomUUID();
            assertThat(sqlStateOf(() -> stmt.executeUpdate("""
                    INSERT INTO word_info (id, dictionary_id, word_value, part_of_speech, target_repetitions,
                            current_repetitions, reset_count)
                    VALUES ('%s', '%s', 'no_created', 'NOUN', 3, 0, 0)
                    """.formatted(wordId, DICT_ID)))).isEqualTo("23502");

            assertThat(sqlStateOf(() -> stmt.executeUpdate("""
                    INSERT INTO word_info_status_event (word_info_id, status)
                    VALUES ('%s', 'NEW')
                    """.formatted(WORD_APPLE)))).isEqualTo("23502");
            assertThat(sqlStateOf(() -> stmt.executeUpdate("""
                    INSERT INTO word_info_status_event (word_info_id, occurred_at)
                    VALUES ('%s', '2026-01-01T10:00:00Z')
                    """.formatted(WORD_APPLE)))).isEqualTo("23502");
        }
    }

    @Test
    void shouldRejectNullUpdateForCreatedAtAndOccurredAt() throws SQLException {
        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement()) {
            assertThat(sqlStateOf(() -> stmt.executeUpdate(
                    "UPDATE word_info SET created_at = NULL WHERE id = '" + WORD_APPLE + "'"))).isEqualTo("23502");
            assertThat(sqlStateOf(() -> stmt.executeUpdate(
                    "UPDATE word_info_status_event SET occurred_at = NULL WHERE word_info_id = '"
                            + WORD_APPLE + "'"))).isEqualTo("23502");
        }
    }

    @Test
    void shouldKeepExistingRowsAndApplyV16OnceAndToEmptyDatabase() throws SQLException {
        for (var dbUrl : new String[]{url,
                emptyUrl}) {
            Flyway.configure().dataSource(dbUrl, TestPostgres.getUsername(), TestPostgres.getPassword()).load()
                    .migrate();
            try (var conn = DriverManager.getConnection(dbUrl, TestPostgres.getUsername(),
                    TestPostgres.getPassword());
                    var stmt = conn.createStatement();
                    var rs = stmt.executeQuery(
                            "SELECT count(*) FROM flyway_schema_history WHERE version = '16' AND success = true")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1)).isEqualTo(1);
            }
        }

        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement()) {
            try (var rs = stmt.executeQuery("SELECT count(*) FROM word_info")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1)).isEqualTo(4);
            }
            try (var rs = stmt.executeQuery(
                    "SELECT current_repetitions, reset_count FROM word_info WHERE id = '" + WORD_HOUSE + "'")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt("current_repetitions")).isEqualTo(1);
                assertThat(rs.getInt("reset_count")).isZero();
            }
            try (var rs = stmt.executeQuery("SELECT count(*) FROM word_info_status_event")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1)).isEqualTo(4);
            }
            try (var rs = stmt.executeQuery(
                    "SELECT count(*) FROM exercise_feedback WHERE exercise_id = '" + LEGACY_EXERCISE + "'")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1)).isEqualTo(1);
            }
        }

        try (var conn = DriverManager.getConnection(emptyUrl, TestPostgres.getUsername(),
                TestPostgres.getPassword());
                var ps = conn.prepareStatement(
                        "SELECT is_nullable FROM information_schema.columns "
                                + "WHERE table_name = 'word_info' AND column_name = 'created_at'");
                var rs = ps.executeQuery()) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getString(1)).isEqualTo("NO");
        }
    }

    @Test
    void deletingWordShouldCascadeItsEventsAsIntegrityGuard() throws SQLException {
        var temporaryWord = UUID.randomUUID();
        try (var conn = DriverManager.getConnection(url, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement()) {
            stmt.execute("""
                    INSERT INTO word_info (id, dictionary_id, word_value, part_of_speech, target_repetitions,
                            current_repetitions, reset_count, created_at, next_review_at)
                    VALUES ('%s', '%s', 'temp', 'NOUN', 3, 0, 0, now(), CURRENT_DATE)
                    """.formatted(temporaryWord, DICT_ID));
            stmt.execute("""
                    INSERT INTO word_info_status_event (word_info_id, status, occurred_at)
                    VALUES ('%s', 'NEW', now())
                    """.formatted(temporaryWord));
            stmt.execute("DELETE FROM word_info WHERE id = '" + temporaryWord + "'");

            try (var rs = stmt.executeQuery(
                    "SELECT count(*) FROM word_info_status_event WHERE word_info_id = '" + temporaryWord + "'")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1)).isZero();
            }
        }
    }

    private static void insertWord(Statement stmt, UUID id, String value, String pos, int target, int current)
            throws SQLException {
        stmt.execute("INSERT INTO word_info (id, dictionary_id, word_value, part_of_speech, "
                + "target_repetitions, current_repetitions, reset_count) VALUES ('" + id + "', '" + DICT_ID
                + "', '" + value + "', '" + pos + "', " + target + ", " + current + ", 0)");
    }

    private static void insertLesson(Statement stmt, UUID id, String status, Instant startedAt, Instant endedAt)
            throws SQLException {
        stmt.execute("INSERT INTO lesson (id, student_id, name, status, started_at, ended_at) VALUES ('"
                + id + "', '" + STUDENT_ID + "', 'Lesson', '" + status + "', '" + startedAt + "', "
                + (endedAt == null ? "NULL" : "'" + endedAt + "'") + ")");
    }

    private static void insertLessonWord(Statement stmt, UUID lessonId, UUID wordId, int position)
            throws SQLException {
        stmt.execute("INSERT INTO lesson_word_info (lesson_id, word_info_id, position) VALUES ('"
                + lessonId + "', '" + wordId + "', " + position + ")");
    }

    private static Instant createdAt(String dbUrl, UUID wordId) throws SQLException {
        try (var conn = DriverManager.getConnection(dbUrl, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement();
                var rs = stmt.executeQuery(
                        "SELECT created_at FROM word_info WHERE id = '" + wordId + "'")) {
            assertThat(rs.next()).isTrue();
            return rs.getObject(1, OffsetDateTime.class).toInstant();
        }
    }

    private static Map<UUID, String> eventsByWord(String dbUrl) throws SQLException {
        var events = new LinkedHashMap<UUID, String>();
        try (var conn = DriverManager.getConnection(dbUrl, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement();
                var rs = stmt.executeQuery(
                        "SELECT word_info_id, status, occurred_at FROM word_info_status_event ORDER BY id")) {
            while (rs.next()) {
                var id = rs.getObject("word_info_id", UUID.class);
                var occurredAt = rs.getObject("occurred_at", OffsetDateTime.class).toInstant();
                var previous = events.put(id, rs.getString("status") + "|" + occurredAt);
                assertThat(previous).as("duplicate event for word %s", id).isNull();
            }
        }
        return events;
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
