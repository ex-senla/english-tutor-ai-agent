package com.hydroyura.eta.testsupport;

import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Singleton-lifecycle-холдер разделяемого Testcontainers-PostgreSQL для всего тестового прогона.
 *
 * <p>Единственная точка создания {@code new PostgreSQLContainer} в тестовом дереве: контейнер
 * стартует eager в static-инициализаторе один раз на JVM и гасится Ryuk-рипером Testcontainers
 * на выходе JVM. JUnit-прогон и Cucumber-прогон (один surefire-JVM) автоматически делят его.</p>
 */
public final class TestPostgres {

    private static final PostgreSQLContainer<?> INSTANCE = new PostgreSQLContainer<>("postgres:17-alpine");

    static {
        INSTANCE.start();
    }

    private TestPostgres() {
    }

    public static String getJdbcUrl() {
        return INSTANCE.getJdbcUrl();
    }

    public static String getUsername() {
        return INSTANCE.getUsername();
    }

    public static String getPassword() {
        return INSTANCE.getPassword();
    }
}
