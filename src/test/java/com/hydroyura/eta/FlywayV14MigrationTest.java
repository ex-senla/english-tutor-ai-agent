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
 * Детерминированная проверка Flyway-миграции V14 (#166 PR-2): колонка {@code teacher.subscription_plan}
 * — {@code VARCHAR(16) NOT NULL DEFAULT 'FREE'}; существующие преподаватели становятся {@code FREE},
 * вставка без колонки получает {@code FREE}, пустая БД проходит миграцию.
 *
 * <p>Отдельные БД на разделяемом {@link TestPostgres}: Flyway применяет V1–V13, тест вставляет
 * legacy-строки, затем Flyway применяет V14.</p>
 */
class FlywayV14MigrationTest {

    private static final String DB_NAME = "migration_v14_test";

    private static final String EMPTY_DB_NAME = "migration_v14_empty_test";

    private static final UUID LEGACY_TEACHER_1 = UUID.fromString("00000000-0000-0000-0000-0000000014a1");

    private static final UUID LEGACY_TEACHER_2 = UUID.fromString("00000000-0000-0000-0000-0000000014a2");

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

        Flyway.configure().dataSource(url, user, password).target("13").load().migrate();
        try (var conn = DriverManager.getConnection(url, user, password);
                var stmt = conn.createStatement()) {
            stmt.execute("INSERT INTO teacher (id, name, admin) VALUES ('" + LEGACY_TEACHER_1 + "', 'Анна', false)");
            stmt.execute("INSERT INTO teacher (id, name, admin) VALUES ('" + LEGACY_TEACHER_2 + "', 'Админ', true)");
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
    void shouldGiveEveryExistingTeacherTheFreePlan() throws SQLException {
        assertThat(plan(url, LEGACY_TEACHER_1)).isEqualTo("FREE");
        assertThat(plan(url, LEGACY_TEACHER_2)).isEqualTo("FREE");
    }

    @Test
    void shouldHaveVarchar16NotNullColumnWithFreeDefault() throws SQLException {
        for (var dbUrl : new String[]{url,
                emptyUrl}) {
            try (var conn = DriverManager.getConnection(dbUrl, TestPostgres.getUsername(), TestPostgres.getPassword());
                    var ps = conn.prepareStatement(
                            "SELECT data_type, character_maximum_length, is_nullable, column_default "
                                    + "FROM information_schema.columns "
                                    + "WHERE table_name = 'teacher' AND column_name = 'subscription_plan'");
                    var rs = ps.executeQuery()) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getString("data_type")).isEqualTo("character varying");
                assertThat(rs.getInt("character_maximum_length")).isEqualTo(16);
                assertThat(rs.getString("is_nullable")).isEqualTo("NO");
                assertThat(rs.getString("column_default")).contains("'FREE'");
            }
        }
    }

    @Test
    void shouldDefaultToFreeWhenInsertOmitsTheColumn() throws SQLException {
        var id = UUID.randomUUID();
        try (var conn = DriverManager.getConnection(emptyUrl, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement()) {
            stmt.execute("INSERT INTO teacher (id, name) VALUES ('" + id + "', 'Новый')");
        }

        assertThat(plan(emptyUrl, id)).isEqualTo("FREE");
    }

    @Test
    void shouldRejectNullPlanAndAllowAnyTextUpToSixteenCharsWithoutCheckConstraint() throws SQLException {
        var id = UUID.randomUUID();
        try (var conn = DriverManager.getConnection(emptyUrl, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement()) {
            stmt.execute("INSERT INTO teacher (id, name, subscription_plan) VALUES ('" + id + "', 'Pro', 'PRO')");
            assertThat(plan(emptyUrl, id)).isEqualTo("PRO");
            try {
                stmt.executeUpdate("UPDATE teacher SET subscription_plan = NULL WHERE id = '" + id + "'");
                throw new AssertionError("NULL must be rejected");
            } catch (SQLException e) {
                assertThat(e.getSQLState()).isEqualTo("23502");
            }
        }
    }

    @Test
    void shouldHaveAppliedV14Migration() throws SQLException {
        for (var dbUrl : new String[]{url,
                emptyUrl}) {
            try (var conn = DriverManager.getConnection(dbUrl, TestPostgres.getUsername(),
                    TestPostgres.getPassword());
                    var stmt = conn.createStatement();
                    var rs = stmt.executeQuery(
                            "SELECT count(*) FROM flyway_schema_history WHERE version = '14' AND success = true")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1)).isEqualTo(1);
            }
        }
    }

    private static String plan(String dbUrl, UUID teacherId) throws SQLException {
        try (var conn = DriverManager.getConnection(dbUrl, TestPostgres.getUsername(), TestPostgres.getPassword());
                var stmt = conn.createStatement();
                var rs = stmt.executeQuery("SELECT subscription_plan FROM teacher WHERE id = '" + teacherId + "'")) {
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
