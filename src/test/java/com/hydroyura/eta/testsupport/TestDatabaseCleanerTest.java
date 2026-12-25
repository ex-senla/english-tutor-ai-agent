package com.hydroyura.eta.testsupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;

class TestDatabaseCleanerTest {

    private final PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);

    private final TestDatabaseCleaner cleaner = new TestDatabaseCleaner(transactionManager);

    @Test
    void shouldUseRequiresNewPropagationForCleanTransaction() {
        assertThat(cleaner.transactionTemplate().getPropagationBehavior())
                .isEqualTo(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Test
    void shouldDeclareTablesInForeignKeySafeOrder() {
        assertThat(TestDatabaseCleaner.TABLES)
                .containsExactly(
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
    }

    @Test
    void shouldDeleteEachTableOnClean() {
        var jdbcTemplate = mock(JdbcTemplate.class);

        cleaner.clean(jdbcTemplate);

        verify(jdbcTemplate, times(TestDatabaseCleaner.TABLES.size())).execute(anyString());
    }
}
