package com.hydroyura.eta.testsupport;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Единый канонический helper очистки доменных таблиц PostgreSQL между тестами.
 *
 * <p>Перечень таблиц — единственный источник правды (17 доменных таблиц в FK-безопасном
 * порядке плюс {@code chat}, без {@code flyway_schema_history}). Очистка выполняется внутри
 * {@code TransactionTemplate} со строгой пропагацией {@code PROPAGATION_REQUIRES_NEW}:
 * {@code @BeforeEach} {@code @Transactional}-теста идёт внутри тестовой транзакции, поэтому
 * {@code REQUIRED} откатил бы очистку вместе с тестом.</p>
 */
public final class TestDatabaseCleaner {

    public static final List<String> TABLES = List.of(
            "exercise_word_info",
            "word_info_translation",
            "word_info_status_event",
            "word_info",
            "lesson_word_info",
            "lesson",
            "student",
            "teacher_identifier",
            "teacher_student",
            "teacher",
            "dictionary",
            "interactive_exercise",
            "exercise_feedback",
            "exercise",
            "support_message",
            "support_thread",
            "audit_log",
            "chat");

    private final TransactionTemplate transactionTemplate;

    public TestDatabaseCleaner(PlatformTransactionManager transactionManager) {
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public void clean(JdbcTemplate jdbcTemplate) {
        transactionTemplate.executeWithoutResult(status -> {
            for (String table : TABLES) {
                jdbcTemplate.execute("DELETE FROM " + table);
            }
        });
    }

    public TransactionTemplate transactionTemplate() {
        return transactionTemplate;
    }
}
