package com.hydroyura.eta.testsupport;

import java.util.HashMap;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.MapPropertySource;

/**
 * Регистрирует datasource-свойства из {@link TestPostgres} как единый источник для всех
 * PostgreSQL-тестовых конфигураций.
 *
 * <p>Подключается через {@code @ContextConfiguration(initializers = ...)} на базовом классе
 * {@code PostgresIntegrationTestBase}: в Boot 4 у {@code @SpringBootTest} нет атрибута
 * {@code initializers}, а initializer-классы мержатся по иерархии и входят в ключ кэша
 * контекстов.</p>
 */
public final class TestcontainersDatasourceInitializer
        implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    @Override
    public void initialize(ConfigurableApplicationContext applicationContext) {
        var properties = new HashMap<String, Object>();
        properties.put("spring.datasource.url", TestPostgres.getJdbcUrl());
        properties.put("spring.datasource.username", TestPostgres.getUsername());
        properties.put("spring.datasource.password", TestPostgres.getPassword());

        applicationContext.getEnvironment().getPropertySources()
                .addFirst(new MapPropertySource("testcontainersDatasource", properties));
    }
}
