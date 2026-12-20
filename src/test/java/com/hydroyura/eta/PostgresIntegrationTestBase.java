package com.hydroyura.eta;

import com.hydroyura.eta.exercise.api.interactive.InteractiveExerciseNotifier;
import com.hydroyura.eta.testsupport.SqlStatementRecorder;
import com.hydroyura.eta.testsupport.TestDatabaseCleaner;
import com.hydroyura.eta.testsupport.TestcontainersDatasourceInitializer;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * База для интеграционных тестов: реальный PostgreSQL через Testcontainers
 * (postgres:17-alpine, как в docker-compose). Spring-контекст поднимается без
 * Telegram/AI credentials — бот и LLM отключены, вызовов к ним нет.
 *
 * <p>Datasource поставляется общим {@link TestcontainersDatasourceInitializer} из
 * singleton-холдера {@code TestPostgres}; контекст переиспользуется между классами, а данные
 * изолируются канонической очисткой {@link TestDatabaseCleaner} в {@code @BeforeEach}.</p>
 */
@SpringBootTest(properties = {
        "telegram.bot.enabled=false",
        "telegram.bot.token=test-token",
        "telegram.bot.username=eta_tutor_bot",
        "spring.ai.openai.api-key=test",
        "spring.ai.openai.base-url=http://localhost:8080",
        "spring.ai.openai.chat.model=test-model",
        "eta.demo-students.enabled=false",
        "spring.jpa.properties.hibernate.generate_statistics=true",
        "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.hydroyura.eta.testsupport.SqlStatementRecorder"
})
@ContextConfiguration(initializers = TestcontainersDatasourceInitializer.class)
public abstract class PostgresIntegrationTestBase {

    @Autowired
    protected EntityManagerFactory entityManagerFactory;

    @Autowired
    protected EntityManager entityManager;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected PlatformTransactionManager transactionManager;

    @MockitoBean(name = "interactiveExerciseNotifier")
    protected InteractiveExerciseNotifier interactiveExerciseNotifier;

    @BeforeEach
    void cleanDatabase() {
        new TestDatabaseCleaner(transactionManager).clean(jdbcTemplate);
    }

    @AfterEach
    void resetSqlStatementRecorder() {
        SqlStatementRecorder.clear();
    }

    protected void clearStatistics() {
        entityManagerFactory.unwrap(SessionFactory.class).getStatistics().clear();
    }

    protected Statistics statistics() {
        return entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    }

    protected void clearSession() {
        entityManager.clear();
    }

    protected QueryWindow measureWindow(Runnable action) {
        clearStatistics();
        action.run();
        var s = statistics();
        return new QueryWindow(
                s.getPrepareStatementCount(),
                s.getQueryExecutionCount(),
                s.getEntityFetchCount(),
                s.getCollectionFetchCount());
    }

    public record QueryWindow(long prepare, long queryExecution, long entityFetch, long collectionFetch) {

        public long lazyFetches() {
            return entityFetch + collectionFetch;
        }
    }
}
