package com.hydroyura.eta.testsupport;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.hibernate.resource.jdbc.spi.StatementInspector;

/**
 * Test-only Hibernate {@link StatementInspector} для построчного DML-контроля
 * write-amplification (issue #136, design D13).
 *
 * <p>Подключается через {@code hibernate.session_factory.statement_inspector} в существующей
 * {@code PostgresIntegrationTestBase} (без нового Spring-контекста). Ведёт статический
 * thread-local буфер: вне окна {@link #start()}/{@link #stop()} инспектор — no-op, буфер
 * сбрасывается в {@link #start()} и {@link #clear()}.</p>
 */
public final class SqlStatementRecorder implements StatementInspector {

    private static final ThreadLocal<List<String>> BUFFER = ThreadLocal.withInitial(ArrayList::new);

    private static final ThreadLocal<Boolean> ACTIVE = ThreadLocal.withInitial(() -> Boolean.FALSE);

    public SqlStatementRecorder() {
    }

    public static void start() {
        BUFFER.get().clear();
        ACTIVE.set(Boolean.TRUE);
    }

    public static void stop() {
        ACTIVE.set(Boolean.FALSE);
    }

    /**
     * Сбрасывает буфер и снимает активность; вызывается в {@code @AfterEach} базового теста.
     */
    public static void clear() {
        ACTIVE.set(Boolean.FALSE);
        BUFFER.get().clear();
    }

    public static List<String> statements() {
        return List.copyOf(BUFFER.get());
    }

    /**
     * DML-инструкции по таблице (регистронезависимо, устойчиво к пробелам/переносам строк):
     * {@code insert into <table>}, {@code update <table>}, {@code delete from <table>}.
     */
    public static List<String> dmlOn(String table) {
        var normalizedTable = table.toLowerCase(Locale.ROOT);
        return BUFFER.get().stream()
                .map(SqlStatementRecorder::normalize)
                .filter(sql -> sql.startsWith("insert into " + normalizedTable)
                        || sql.startsWith("update " + normalizedTable)
                        || sql.startsWith("delete from " + normalizedTable))
                .toList();
    }

    private static String normalize(String sql) {
        return sql.replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
    }

    @Override
    public String inspect(String sql) {
        if (Boolean.TRUE.equals(ACTIVE.get())) {
            BUFFER.get().add(sql);
        }
        return sql;
    }
}
